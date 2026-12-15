package pt.ua.kinetiq.fleet.lifecycle.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeLifecycleStateMachine;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;
import pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent;
import pt.ua.kinetiq.fleet.lifecycle.events.BikeStateChangedEvent;
import pt.ua.kinetiq.fleet.lifecycle.persistence.Bike;
import pt.ua.kinetiq.fleet.lifecycle.persistence.BikeRepository;
import pt.ua.kinetiq.fleet.lifecycle.persistence.BikeStateTransition;
import pt.ua.kinetiq.fleet.lifecycle.persistence.BikeStateTransitionRepository;
import pt.ua.kinetiq.fleet.maintenance.MaintenanceTicketRepository;
import pt.ua.kinetiq.fleet.trips.TripEndReason;
import pt.ua.kinetiq.fleet.trips.TripRecorder;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Único ponto de entrada para mudar o estado de uma bicicleta.
 * Faz, numa só transação: valida com a máquina de estados, grava o novo estado,
 * grava a linha de histórico, abre ou fecha a viagem (KIQ-72) e prepara o evento para o Kafka.
 *
 * <p>Uma bicicleta em uso nunca vai diretamente para manutenção (KIQ-69): se tiver um ticket por
 * resolver quando a viagem termina, o END_TRIP é seguido de SEND_TO_MAINTENANCE (papel SYSTEM)
 * na mesma transação, por isso a bicicleta nunca fica disponível.
 */
@Service
public class BikeLifecycleService {

    /** actorId usado quando é o sistema a mandar a bicicleta para manutenção no fim da viagem. */
    static final String MAINTENANCE_ACTOR = "maintenance-ticket";

    private final BikeRepository bikes;
    private final BikeStateTransitionRepository history;
    private final BikeLifecycleStateMachine stateMachine;
    private final ApplicationEventPublisher events;
    private final TripRecorder trips;
    private final MaintenanceTicketRepository tickets;
    private final Clock clock;

    public BikeLifecycleService(BikeRepository bikes, BikeStateTransitionRepository history,
                                BikeLifecycleStateMachine stateMachine, ApplicationEventPublisher events,
                                TripRecorder trips, MaintenanceTicketRepository tickets, Clock clock) {
        this.bikes = bikes;
        this.history = history;
        this.stateMachine = stateMachine;
        this.events = events;
        this.trips = trips;
        this.tickets = tickets;
        this.clock = clock;
    }

    @Transactional
    public Bike applyEvent(String bikeId, LifecycleEvent event, ActorRole role, String actorId, String reason) {
        Bike bike = bikes.findById(bikeId).orElseThrow(() -> new BikeNotFoundException(bikeId));
        BikeState from = bike.getState();
        BikeState to = stateMachine.next(from, event, role); // lança exceção se não for permitido
        Instant now = clock.instant();

        boolean toMaintenance = event == LifecycleEvent.END_TRIP && tickets.hasUnresolvedForBike(bikeId);

        transition(bike, from, to, event, role, actorId, reason, now);
        if (event == LifecycleEvent.START_TRIP) {
            trips.start(bikeId, actorId != null ? actorId : role.name(), now);
        } else if (event == LifecycleEvent.END_TRIP) {
            trips.close(bikeId, now, toMaintenance ? TripEndReason.MAINTENANCE : TripEndReason.RIDER);
        }

        if (toMaintenance) {
            // 1 µs depois, para o histórico ficar por ordem.
            Instant next = now.plusNanos(1_000);
            BikeState after = stateMachine.next(to, LifecycleEvent.SEND_TO_MAINTENANCE, ActorRole.SYSTEM);
            transition(bike, to, after, LifecycleEvent.SEND_TO_MAINTENANCE, ActorRole.SYSTEM, MAINTENANCE_ACTOR,
                    "Open maintenance ticket", next);
        }
        return bike;
    }

    private void transition(Bike bike, BikeState from, BikeState to, LifecycleEvent event, ActorRole role,
                            String actorId, String reason, Instant at) {
        bike.changeState(to, at);
        bikes.save(bike);
        history.save(new BikeStateTransition(bike.getBikeId(), from, to, event, role, actorId, reason, at));
        events.publishEvent(new BikeStateChangedEvent(
                BikeStateChangedEvent.SCHEMA_VERSION, UUID.randomUUID().toString(), bike.getBikeId(),
                at.toEpochMilli(), from, to, event, role, actorId, reason));
    }

    @Transactional(readOnly = true)
    public Bike getBike(String bikeId) {
        return bikes.findById(bikeId).orElseThrow(() -> new BikeNotFoundException(bikeId));
    }

    @Transactional(readOnly = true)
    public List<BikeStateTransition> getHistory(String bikeId) {
        if (!bikes.existsById(bikeId)) {
            throw new BikeNotFoundException(bikeId);
        }
        return history.findByBikeIdOrderByOccurredAtDesc(bikeId);
    }

    public Set<LifecycleEvent> allowedEvents(BikeState state, ActorRole role) {
        return role == null ? stateMachine.allowedEvents(state) : stateMachine.allowedEvents(state, role);
    }
}
