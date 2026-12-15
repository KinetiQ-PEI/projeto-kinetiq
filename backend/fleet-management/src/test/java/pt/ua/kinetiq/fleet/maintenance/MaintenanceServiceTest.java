package pt.ua.kinetiq.fleet.maintenance;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;
import pt.ua.kinetiq.fleet.lifecycle.persistence.Bike;
import pt.ua.kinetiq.fleet.lifecycle.service.BikeLifecycleService;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.FLEET_OPERATOR;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.MAINTENANCE_TECHNICIAN;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.RIDER;
import static pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent.COMPLETE_REPAIR;
import static pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent.END_TRIP;
import static pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent.RETIRE;
import static pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent.SEND_TO_MAINTENANCE;

class MaintenanceServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final String BIKE = "MB-2026-042";
    private static final UUID TICKET = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID ALERT = UUID.fromString("00000000-0000-4000-8000-0000000000a1");

    private MaintenanceTicketRepository tickets;
    private AlertRepository alerts;
    private BikeLifecycleService lifecycle;
    private MaintenanceService service;

    @BeforeEach
    void setUp() {
        tickets = mock(MaintenanceTicketRepository.class);
        alerts = mock(AlertRepository.class);
        lifecycle = mock(BikeLifecycleService.class);
        service = new MaintenanceService(tickets, alerts, lifecycle, Clock.fixed(NOW, ZoneOffset.UTC));
        when(tickets.insert(any(), any(), any(), any(), any(), any(), any())).thenReturn(TICKET);
        when(tickets.findById(TICKET)).thenReturn(Optional.of(ticket(TicketStatus.OPEN, null)));
    }

    private static Bike bike(BikeState state) {
        Bike bike = new Bike(BIKE, NOW.minusSeconds(3600));
        if (state != BikeState.AVAILABLE) {
            bike.changeState(state, NOW.minusSeconds(600));
        }
        return bike;
    }

    private static MaintenanceTicket ticket(TicketStatus status, String assignedTo) {
        return new MaintenanceTicket(TICKET, "T-0001", BIKE, null, TicketSource.OPERATOR, "WARNING", "Brakes", null,
                status, assignedTo, null, null, null, NOW, null, null);
    }

    @Test
    void ticketOnAnAvailableBikeTakesItOutOfServiceAtOnce() {
        when(lifecycle.getBike(BIKE)).thenReturn(bike(BikeState.AVAILABLE));

        service.open(BIKE, null, "Brakes", FLEET_OPERATOR, "op-1");

        verify(tickets).insert(eq(BIKE), eq(null), eq(TicketSource.OPERATOR), eq("WARNING"), eq("Brakes"),
                eq("Brakes"), eq(NOW));
        verify(lifecycle).applyEvent(eq(BIKE), eq(SEND_TO_MAINTENANCE), eq(FLEET_OPERATOR), eq("op-1"), anyString());
    }

    @Test
    void ticketOnABikeInUseWaitsForTheEndOfTheTrip() {
        when(lifecycle.getBike(BIKE)).thenReturn(bike(BikeState.IN_USE));

        service.open(BIKE, null, "Brakes", FLEET_OPERATOR, "op-1");

        verify(tickets).insert(any(), any(), any(), any(), any(), any(), any());
        verify(lifecycle, never()).applyEvent(any(), any(), any(), any(), any());
    }

    @Test
    void ticketFromAnMlAlertTakesSourceSeverityAndTitleFromTheAlert() {
        when(lifecycle.getBike(BIKE)).thenReturn(bike(BikeState.AVAILABLE));
        when(alerts.findById(ALERT)).thenReturn(Optional.of(new FleetAlert("1.0", ALERT, BIKE, NOW.toEpochMilli(),
                "ML_ANOMALY", "CRITICAL", "LIBRARY_HUB", "Abnormal battery drain (3×)", "OPEN")));

        service.open(BIKE, ALERT, null, FLEET_OPERATOR, "op-1");

        verify(tickets).insert(eq(BIKE), eq(ALERT), eq(TicketSource.ML_ANOMALY), eq("CRITICAL"),
                eq("Abnormal battery drain (3×)"), eq(null), eq(NOW));
    }

    @Test
    void alertThatAlreadyHasATicketIsAConflict() {
        when(lifecycle.getBike(BIKE)).thenReturn(bike(BikeState.AVAILABLE));
        when(alerts.findById(ALERT)).thenReturn(Optional.of(new FleetAlert("1.0", ALERT, BIKE, NOW.toEpochMilli(),
                "LOW_BATTERY", "WARNING", null, "Low battery (12%)", "TICKET_OPEN")));
        when(tickets.hasUnresolvedForAlert(ALERT)).thenReturn(true);

        assertThatThrownBy(() -> service.open(BIKE, ALERT, null, FLEET_OPERATOR, "op-1"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(tickets, never()).insert(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void riderCannotOpenTicketsDirectly() {
        assertThatThrownBy(() -> service.open(BIKE, null, "Flat tyre", RIDER, "r1"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void breakdownOpensATicketAndEndsTheTrip() {
        when(lifecycle.getBike(BIKE)).thenReturn(bike(BikeState.IN_USE));

        service.reportBreakdown(BIKE, "rider-7", "Chain broke");

        verify(tickets).insert(eq(BIKE), eq(null), eq(TicketSource.RIDER_REPORT), eq("WARNING"), eq("Chain broke"),
                eq("Chain broke"), eq(NOW));
        verify(lifecycle).applyEvent(eq(BIKE), eq(END_TRIP), eq(RIDER), eq("rider-7"), anyString());
    }

    @Test
    void breakdownOfABikeNotInUseIsAConflict() {
        when(lifecycle.getBike(BIKE)).thenReturn(bike(BikeState.AVAILABLE));

        assertThatThrownBy(() -> service.reportBreakdown(BIKE, "rider-7", "Chain broke"))
                .isInstanceOf(ResponseStatusException.class);
        verify(tickets, never()).insert(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void claimingATicketThatIsNotOpenIsAConflict() {
        when(tickets.claim(TICKET, "tech-1", NOW)).thenReturn(0);
        when(tickets.findById(TICKET)).thenReturn(Optional.of(ticket(TicketStatus.CLAIMED, "tech-2")));

        assertThatThrownBy(() -> service.claim(TICKET, MAINTENANCE_TECHNICIAN, "tech-1"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void repairingTheLastTicketReturnsTheBikeToTheFleet() {
        when(tickets.findById(TICKET)).thenReturn(Optional.of(ticket(TicketStatus.CLAIMED, "tech-1")));
        when(lifecycle.getBike(BIKE)).thenReturn(bike(BikeState.IN_MAINTENANCE));
        when(tickets.hasUnresolvedForBike(BIKE)).thenReturn(false);

        service.resolve(TICKET, MAINTENANCE_TECHNICIAN, "tech-1", TicketResolution.REPAIRED, "New pads");

        verify(tickets).resolve(TICKET, TicketResolution.REPAIRED, "New pads", NOW);
        verify(lifecycle).applyEvent(eq(BIKE), eq(COMPLETE_REPAIR), eq(MAINTENANCE_TECHNICIAN), eq("tech-1"), anyString());
    }

    @Test
    void repairingWhileAnotherTicketIsOpenKeepsTheBikeInMaintenance() {
        when(tickets.findById(TICKET)).thenReturn(Optional.of(ticket(TicketStatus.CLAIMED, "tech-1")));
        when(lifecycle.getBike(BIKE)).thenReturn(bike(BikeState.IN_MAINTENANCE));
        when(tickets.hasUnresolvedForBike(BIKE)).thenReturn(true);

        service.resolve(TICKET, MAINTENANCE_TECHNICIAN, "tech-1", TicketResolution.REPAIRED, null);

        verify(lifecycle, never()).applyEvent(any(), any(), any(), any(), any());
    }

    @Test
    void retiringRetiresTheBike() {
        when(tickets.findById(TICKET)).thenReturn(Optional.of(ticket(TicketStatus.CLAIMED, "tech-1")));
        when(lifecycle.getBike(BIKE)).thenReturn(bike(BikeState.IN_MAINTENANCE));

        service.resolve(TICKET, MAINTENANCE_TECHNICIAN, "tech-1", TicketResolution.RETIRED, "Frame cracked");

        verify(lifecycle).applyEvent(eq(BIKE), eq(RETIRE), eq(MAINTENANCE_TECHNICIAN), eq("tech-1"), anyString());
    }

    @Test
    void onlyTheAssignedTechnicianCanResolve() {
        when(tickets.findById(TICKET)).thenReturn(Optional.of(ticket(TicketStatus.CLAIMED, "tech-2")));

        assertThatThrownBy(() -> service.resolve(TICKET, MAINTENANCE_TECHNICIAN, "tech-1", TicketResolution.REPAIRED, null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        verify(tickets, never()).resolve(any(), any(), any(), any());
    }
}
