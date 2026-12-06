package pt.ua.kinetiq.fleet.lifecycle.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeLifecycleStateMachine;
import pt.ua.kinetiq.fleet.lifecycle.domain.InvalidTransitionException;
import pt.ua.kinetiq.fleet.lifecycle.domain.TransitionNotPermittedException;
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
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.FLEET_OPERATOR;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.MAINTENANCE_TECHNICIAN;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.RIDER;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.SYSTEM;
import static pt.ua.kinetiq.fleet.lifecycle.domain.BikeState.AVAILABLE;
import static pt.ua.kinetiq.fleet.lifecycle.domain.BikeState.IN_MAINTENANCE;
import static pt.ua.kinetiq.fleet.lifecycle.domain.BikeState.IN_USE;
import static pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent.COMPLETE_REPAIR;
import static pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent.END_TRIP;
import static pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent.SEND_TO_MAINTENANCE;
import static pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent.START_TRIP;

class BikeLifecycleServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-22T10:00:00Z");
    private static final String BIKE = "MB-2026-042";

    private BikeRepository bikes;
    private BikeStateTransitionRepository history;
    private ApplicationEventPublisher events;
    private TripRecorder trips;
    private MaintenanceTicketRepository tickets;
    private BikeLifecycleService service;

    @BeforeEach
    void setUp() {
        bikes = mock(BikeRepository.class);
        history = mock(BikeStateTransitionRepository.class);
        events = mock(ApplicationEventPublisher.class);
        trips = mock(TripRecorder.class);
        tickets = mock(MaintenanceTicketRepository.class);
        service = new BikeLifecycleService(bikes, history, new BikeLifecycleStateMachine(), events, trips, tickets,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void validTransitionUpdatesStateWritesHistoryAndPublishesEvent() {
        Bike bike = new Bike(BIKE, NOW.minusSeconds(3600));
        when(bikes.findById(BIKE)).thenReturn(Optional.of(bike));

        Bike result = service.applyEvent(BIKE, SEND_TO_MAINTENANCE, SYSTEM, "ml-module", "Battery draining 3x faster");

        assertThat(result.getState()).isEqualTo(IN_MAINTENANCE);
        assertThat(result.getStateChangedAt()).isEqualTo(NOW);
        verify(bikes).save(bike);

        ArgumentCaptor<BikeStateTransition> row = ArgumentCaptor.forClass(BikeStateTransition.class);
        verify(history).save(row.capture());
        assertThat(row.getValue().getFromState()).isEqualTo(AVAILABLE);
        assertThat(row.getValue().getToState()).isEqualTo(IN_MAINTENANCE);
        assertThat(row.getValue().getActorId()).isEqualTo("ml-module");
        assertThat(row.getValue().getOccurredAt()).isEqualTo(NOW);

        ArgumentCaptor<BikeStateChangedEvent> sent = ArgumentCaptor.forClass(BikeStateChangedEvent.class);
        verify(events).publishEvent(sent.capture());
        assertThat(sent.getValue().bikeId()).isEqualTo(BIKE);
        assertThat(sent.getValue().previousState()).isEqualTo(AVAILABLE);
        assertThat(sent.getValue().newState()).isEqualTo(IN_MAINTENANCE);
        assertThat(sent.getValue().timestamp()).isEqualTo(NOW.toEpochMilli());
        assertThat(sent.getValue().schemaVersion()).isEqualTo("1.0");
    }

    @Test
    void invalidTransitionChangesNothing() {
        Bike bike = new Bike(BIKE, NOW);
        when(bikes.findById(BIKE)).thenReturn(Optional.of(bike));

        assertThatThrownBy(() -> service.applyEvent(BIKE, COMPLETE_REPAIR, MAINTENANCE_TECHNICIAN, "t1", null))
                .isInstanceOf(InvalidTransitionException.class);

        assertThat(bike.getState()).isEqualTo(AVAILABLE);
        verify(bikes, never()).save(any());
        verify(history, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void roleWithoutPermissionChangesNothing() {
        Bike bike = new Bike(BIKE, NOW);
        when(bikes.findById(BIKE)).thenReturn(Optional.of(bike));

        assertThatThrownBy(() -> service.applyEvent(BIKE, SEND_TO_MAINTENANCE, RIDER, "r1", null))
                .isInstanceOf(TransitionNotPermittedException.class);

        assertThat(bike.getState()).isEqualTo(AVAILABLE);
        verify(history, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void unknownBikeIsReported() {
        when(bikes.findById("MB-2026-999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.applyEvent("MB-2026-999", START_TRIP, RIDER, "r1", null))
                .isInstanceOf(BikeNotFoundException.class);
    }

    @Test
    void startTripOpensATripForTheRider() {
        when(bikes.findById(BIKE)).thenReturn(Optional.of(new Bike(BIKE, NOW)));

        service.applyEvent(BIKE, START_TRIP, RIDER, "rider-7", null);

        verify(trips).start(BIKE, "rider-7", NOW);
    }

    @Test
    void endTripClosesTheTripAsEndedByTheRider() {
        Bike bike = new Bike(BIKE, NOW.minusSeconds(600));
        bike.changeState(IN_USE, NOW.minusSeconds(600));
        when(bikes.findById(BIKE)).thenReturn(Optional.of(bike));

        service.applyEvent(BIKE, END_TRIP, RIDER, "rider-7", null);

        verify(trips).close(BIKE, NOW, TripEndReason.RIDER);
    }

    @Test
    void bikeInUseCannotGoStraightToMaintenance() {
        Bike bike = new Bike(BIKE, NOW.minusSeconds(600));
        bike.changeState(IN_USE, NOW.minusSeconds(600));
        when(bikes.findById(BIKE)).thenReturn(Optional.of(bike));

        assertThatThrownBy(() -> service.applyEvent(BIKE, SEND_TO_MAINTENANCE, FLEET_OPERATOR, "op-1", "Brakes"))
                .isInstanceOf(InvalidTransitionException.class);
        verifyNoInteractions(trips);
    }

    @Test
    void endTripWithAnOpenTicketSendsTheBikeToMaintenance() {
        Bike bike = new Bike(BIKE, NOW.minusSeconds(600));
        bike.changeState(IN_USE, NOW.minusSeconds(600));
        when(bikes.findById(BIKE)).thenReturn(Optional.of(bike));
        when(tickets.hasUnresolvedForBike(BIKE)).thenReturn(true);

        Bike result = service.applyEvent(BIKE, END_TRIP, RIDER, "rider-7", "Breakdown: brakes");

        assertThat(result.getState()).isEqualTo(IN_MAINTENANCE);
        verify(trips).close(BIKE, NOW, TripEndReason.MAINTENANCE);

        // Duas linhas de histórico: IN_USE → AVAILABLE (rider) e AVAILABLE → IN_MAINTENANCE (sistema).
        ArgumentCaptor<BikeStateTransition> rows = ArgumentCaptor.forClass(BikeStateTransition.class);
        verify(history, times(2)).save(rows.capture());
        assertThat(rows.getAllValues().get(0).getToState()).isEqualTo(AVAILABLE);
        assertThat(rows.getAllValues().get(1).getToState()).isEqualTo(IN_MAINTENANCE);
        assertThat(rows.getAllValues().get(1).getActorRole()).isEqualTo(SYSTEM);
        verify(events, times(2)).publishEvent(any(Object.class));
    }

    @Test
    void transitionsOutsideATripDoNotTouchTrips() {
        when(bikes.findById(BIKE)).thenReturn(Optional.of(new Bike(BIKE, NOW)));

        service.applyEvent(BIKE, SEND_TO_MAINTENANCE, SYSTEM, "ml-module", null);

        verifyNoInteractions(trips);
    }

    @Test
    void historyOfUnknownBikeIsReported() {
        when(bikes.existsById("MB-2026-999")).thenReturn(false);

        assertThatThrownBy(() -> service.getHistory("MB-2026-999"))
                .isInstanceOf(BikeNotFoundException.class);
    }
}
