package pt.ua.kinetiq.fleet.maintenance;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import pt.ua.kinetiq.fleet.security.SecurityConfig;
import pt.ua.kinetiq.fleet.security.TestJwt;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.FLEET_ANALYST;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.FLEET_OPERATOR;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.MAINTENANCE_TECHNICIAN;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.RIDER;

@WebMvcTest(MaintenanceController.class)
@Import(SecurityConfig.class)
class MaintenanceControllerTest {

    private static final UUID TICKET = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID ALERT = UUID.fromString("00000000-0000-4000-8000-0000000000a1");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private MaintenanceService service;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static MaintenanceTicket ticket() {
        return new MaintenanceTicket(TICKET, "T-0001", "MB-2026-042", null, TicketSource.OPERATOR, "WARNING",
                "Brakes", null, TicketStatus.OPEN, null, null, null, null,
                Instant.parse("2026-12-05T10:00:00Z"), null, null);
    }

    @Test
    void openAlertsHaveTheirHandling() throws Exception {
        when(service.openAlerts()).thenReturn(List.of(new FleetAlert("1.0", ALERT, "MB-2026-042", 1L,
                "LOW_BATTERY", "WARNING", "LIBRARY_HUB", "Low battery (12%)", "ACKNOWLEDGED")));

        mvc.perform(get("/alerts").param("status", "open").with(TestJwt.as(MAINTENANCE_TECHNICIAN, "tech-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].alertType").value("LOW_BATTERY"))
                .andExpect(jsonPath("$[0].zoneId").value("LIBRARY_HUB"))
                .andExpect(jsonPath("$[0].handling").value("ACKNOWLEDGED"));
    }

    @Test
    void acknowledgingAnUnknownAlertIs404() throws Exception {
        when(service.acknowledge(ALERT)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "no"));

        mvc.perform(post("/alerts/{id}/acknowledge", ALERT).with(TestJwt.as(FLEET_OPERATOR, "op-1")))
                .andExpect(status().isNotFound());
    }

    @Test
    void openingATicketUsesTheActorFromTheToken() throws Exception {
        when(service.open(eq("MB-2026-042"), eq(null), eq("Brakes"), eq(FLEET_OPERATOR), eq("op-1")))
                .thenReturn(ticket());

        mvc.perform(post("/maintenance-tickets")
                        .with(TestJwt.as(FLEET_OPERATOR, "op-1"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"bikeId": "MB-2026-042", "reason": "Brakes", "actorRole": "SYSTEM", "actorId": "fake"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("T-0001"))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void ticketWithAnInvalidBikeIdIsABadRequest() throws Exception {
        mvc.perform(post("/maintenance-tickets")
                        .with(TestJwt.as(FLEET_OPERATOR, "op-1"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"bikeId": "bike-42"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ticketsCanBeFilteredByStatus() throws Exception {
        when(service.tickets(TicketStatus.OPEN)).thenReturn(List.of(ticket()));

        mvc.perform(get("/maintenance-tickets").param("status", "OPEN").with(TestJwt.as(MAINTENANCE_TECHNICIAN, "tech-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ticketId").value(TICKET.toString()));
    }

    @Test
    void technicianClaimsAndResolvesWithTheirTokenId() throws Exception {
        when(service.claim(TICKET, MAINTENANCE_TECHNICIAN, "tech-1")).thenReturn(ticket());
        when(service.resolve(TICKET, MAINTENANCE_TECHNICIAN, "tech-1", TicketResolution.REPAIRED, "Brakes replaced"))
                .thenReturn(ticket());

        mvc.perform(post("/maintenance-tickets/{id}/claim", TICKET).with(TestJwt.as(MAINTENANCE_TECHNICIAN, "tech-1")))
                .andExpect(status().isOk());
        mvc.perform(post("/maintenance-tickets/{id}/resolve", TICKET)
                        .with(TestJwt.as(MAINTENANCE_TECHNICIAN, "tech-1"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"resolution": "REPAIRED", "notes": "Brakes replaced"}
                                """))
                .andExpect(status().isOk());

        verify(service).claim(TICKET, MAINTENANCE_TECHNICIAN, "tech-1");
        verify(service).resolve(TICKET, MAINTENANCE_TECHNICIAN, "tech-1", TicketResolution.REPAIRED, "Brakes replaced");
    }

    @Test
    void breakdownReturns201WithTheRiderFromTheToken() throws Exception {
        when(service.reportBreakdown(eq("MB-2026-042"), eq("rider-7"), any())).thenReturn(ticket());

        mvc.perform(post("/bikes/{id}/breakdown", "MB-2026-042")
                        .with(TestJwt.as(RIDER, "rider-7"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"reason": "Chain broke"}
                                """))
                .andExpect(status().isCreated());
    }

    // ---------- Quem pode ----------

    @Test
    void withoutTokenIs401() throws Exception {
        mvc.perform(get("/alerts"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void riderCannotSeeAlertsOrTickets() throws Exception {
        mvc.perform(get("/alerts").with(TestJwt.as(RIDER, "rider-7")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/maintenance-tickets").with(TestJwt.as(RIDER, "rider-7")))
                .andExpect(status().isForbidden());

        verify(service, never()).openAlerts();
    }

    @Test
    void analystCanSeeAlertsButNotAcknowledgeThem() throws Exception {
        when(service.openAlerts()).thenReturn(List.of());

        mvc.perform(get("/alerts").with(TestJwt.as(FLEET_ANALYST, "analyst-1")))
                .andExpect(status().isOk());
        mvc.perform(post("/alerts/{id}/acknowledge", ALERT).with(TestJwt.as(FLEET_ANALYST, "analyst-1")))
                .andExpect(status().isForbidden());

        verify(service, never()).acknowledge(any());
    }

    @Test
    void onlyRidersReportBreakdowns() throws Exception {
        mvc.perform(post("/bikes/{id}/breakdown", "MB-2026-042")
                        .with(TestJwt.as(FLEET_OPERATOR, "op-1"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"reason": "Chain broke"}
                                """))
                .andExpect(status().isForbidden());

        verify(service, never()).reportBreakdown(any(), any(), any());
    }
}
