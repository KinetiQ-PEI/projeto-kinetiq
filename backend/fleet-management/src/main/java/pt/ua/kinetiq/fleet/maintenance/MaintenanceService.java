package pt.ua.kinetiq.fleet.maintenance;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;
import pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent;
import pt.ua.kinetiq.fleet.lifecycle.persistence.Bike;
import pt.ua.kinetiq.fleet.lifecycle.service.BikeLifecycleService;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Alertas e tickets de manutenção (KIQ-69, UC05–UC07). As mudanças de estado da bicicleta passam
 * sempre pelo BikeLifecycleService, para ficarem no histórico e no Kafka.
 *
 * <p>Regras:
 * <ul>
 *   <li>Abrir um ticket numa bicicleta AVAILABLE põe-na logo em IN_MAINTENANCE.</li>
 *   <li>Uma bicicleta IN_USE não vai diretamente para manutenção: o ticket fica OPEN e, no END_TRIP,
 *       a bicicleta segue para IN_MAINTENANCE (ver BikeLifecycleService).</li>
 *   <li>O rider que reporta uma avaria abre o ticket e termina a viagem de uma vez.</li>
 *   <li>Resolver como REPAIRED devolve a bicicleta à frota, se não houver outro ticket por resolver;
 *       como RETIRED retira-a.</li>
 * </ul>
 */
@Service
public class MaintenanceService {

    private static final Set<ActorRole> CAN_OPEN_TICKETS =
            Set.of(ActorRole.FLEET_OPERATOR, ActorRole.MAINTENANCE_TECHNICIAN, ActorRole.SYSTEM);
    private static final int TITLE_MAX = 160;

    private final MaintenanceTicketRepository tickets;
    private final AlertRepository alerts;
    private final BikeLifecycleService lifecycle;
    private final Clock clock;

    public MaintenanceService(MaintenanceTicketRepository tickets, AlertRepository alerts,
                              BikeLifecycleService lifecycle, Clock clock) {
        this.tickets = tickets;
        this.alerts = alerts;
        this.lifecycle = lifecycle;
        this.clock = clock;
    }

    // ---------- Alertas ----------

    @Transactional(readOnly = true)
    public List<FleetAlert> openAlerts() {
        return alerts.findOpen();
    }

    @Transactional
    public FleetAlert acknowledge(UUID alertId) {
        if (alerts.acknowledge(alertId, clock.instant()) == 0) {
            throw notFound("Alert " + alertId + " does not exist");
        }
        return alerts.findById(alertId).orElseThrow();
    }

    // ---------- Tickets ----------

    @Transactional(readOnly = true)
    public List<MaintenanceTicket> tickets(TicketStatus status) {
        return tickets.findAll(status);
    }

    @Transactional(readOnly = true)
    public MaintenanceTicket ticket(UUID ticketId) {
        return tickets.findById(ticketId).orElseThrow(() -> notFound("Ticket " + ticketId + " does not exist"));
    }

    /** Operador, técnico ou sistema abre um ticket, a partir de um alerta ou à mão. */
    @Transactional
    public MaintenanceTicket open(String bikeId, UUID alertId, String reason, ActorRole role, String actorId) {
        if (!CAN_OPEN_TICKETS.contains(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, role + " cannot open maintenance tickets");
        }
        Bike bike = lifecycle.getBike(bikeId);
        if (bike.getState() == BikeState.RETIRED) {
            throw conflict("Bike " + bikeId + " is retired");
        }

        FleetAlert alert = null;
        if (alertId != null) {
            alert = alerts.findById(alertId).orElseThrow(() -> notFound("Alert " + alertId + " does not exist"));
            if (!alert.bikeId().equals(bikeId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Alert " + alertId + " is about bike " + alert.bikeId() + ", not " + bikeId);
            }
            if (tickets.hasUnresolvedForAlert(alertId)) {
                throw conflict("Alert " + alertId + " already has an open ticket");
            }
        }

        TicketSource source = alert != null
                ? ("ML_ANOMALY".equals(alert.alertType()) ? TicketSource.ML_ANOMALY : TicketSource.RULE)
                : (role == ActorRole.SYSTEM ? TicketSource.RULE : TicketSource.OPERATOR);
        String severity = alert != null ? alert.severity() : "WARNING";
        String title = firstNonBlank(alert != null ? alert.details() : null, reason, "Maintenance requested");

        UUID ticketId = tickets.insert(bikeId, alertId, source, severity, shorten(title), reason, clock.instant());

        // AVAILABLE: sai logo de circulação. IN_USE: fica para o END_TRIP. IN_MAINTENANCE: já está.
        if (bike.getState() == BikeState.AVAILABLE) {
            lifecycle.applyEvent(bikeId, LifecycleEvent.SEND_TO_MAINTENANCE, role, actorId,
                    "Maintenance ticket opened");
        }
        return ticket(ticketId);
    }

    /** O rider reporta uma avaria: abre o ticket e termina a viagem; a bicicleta vai para IN_MAINTENANCE. */
    @Transactional
    public MaintenanceTicket reportBreakdown(String bikeId, String riderId, String reason) {
        Bike bike = lifecycle.getBike(bikeId);
        if (bike.getState() != BikeState.IN_USE) {
            throw conflict("Bike " + bikeId + " is not in use (" + bike.getState() + ")");
        }
        String title = firstNonBlank(reason, "Breakdown reported by rider");
        UUID ticketId = tickets.insert(bikeId, null, TicketSource.RIDER_REPORT, "WARNING", shorten(title), reason,
                clock.instant());
        // Com o ticket aberto, o END_TRIP leva a bicicleta para IN_MAINTENANCE e fecha a viagem como MAINTENANCE.
        lifecycle.applyEvent(bikeId, LifecycleEvent.END_TRIP, ActorRole.RIDER, riderId, "Breakdown: " + title);
        return ticket(ticketId);
    }

    /** Um técnico aceita o ticket. */
    @Transactional
    public MaintenanceTicket claim(UUID ticketId, ActorRole role, String technicianId) {
        requireTechnician(role);
        if (tickets.claim(ticketId, technicianId, clock.instant()) == 0) {
            MaintenanceTicket current = ticket(ticketId);
            throw conflict("Ticket " + current.code() + " is " + current.status() + ", not OPEN");
        }
        return ticket(ticketId);
    }

    /** O técnico que aceitou o ticket resolve-o: REPAIRED devolve a bicicleta à frota, RETIRED retira-a. */
    @Transactional
    public MaintenanceTicket resolve(UUID ticketId, ActorRole role, String technicianId,
                                     TicketResolution resolution, String notes) {
        requireTechnician(role);
        MaintenanceTicket current = ticket(ticketId);
        if (current.status() != TicketStatus.CLAIMED) {
            throw conflict("Ticket " + current.code() + " is " + current.status() + ", not CLAIMED");
        }
        if (!technicianId.equals(current.assignedTo())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Ticket " + current.code() + " is assigned to another technician");
        }
        Bike bike = lifecycle.getBike(current.bikeId());
        if (resolution == TicketResolution.RETIRED && bike.getState() == BikeState.IN_USE) {
            throw conflict("Bike " + bike.getBikeId() + " is in use: the trip must end before it is retired");
        }

        tickets.resolve(ticketId, resolution, notes, clock.instant());

        String reason = "Ticket " + current.code() + " resolved";
        if (resolution == TicketResolution.RETIRED) {
            lifecycle.applyEvent(bike.getBikeId(), LifecycleEvent.RETIRE, role, technicianId, reason);
        } else if (bike.getState() == BikeState.IN_MAINTENANCE && !tickets.hasUnresolvedForBike(bike.getBikeId())) {
            lifecycle.applyEvent(bike.getBikeId(), LifecycleEvent.COMPLETE_REPAIR, role, technicianId, reason);
        }
        return ticket(ticketId);
    }

    private static void requireTechnician(ActorRole role) {
        if (role != ActorRole.MAINTENANCE_TECHNICIAN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only maintenance technicians can do this");
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private static String shorten(String title) {
        return title.length() <= TITLE_MAX ? title : title.substring(0, TITLE_MAX - 1) + "…";
    }

    private static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
