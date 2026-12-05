package pt.ua.kinetiq.fleet.maintenance;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.FLEET_OPERATOR;

@WebMvcTest(MaintenanceController.class)
class MaintenanceControllerTest {

    private static final UUID TICKET = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID ALERT = UUID.fromString("00000000-0000-4000-8000-0000000000a1");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private MaintenanceService service;

    private static MaintenanceTicket ticket() {
        return new MaintenanceTicket(TICKET, "T-0001", "MB-2026-042", null, TicketSource.OPERATOR, "WARNING",
                "Brakes", null, TicketStatus.OPEN, null, null, null, null,
                Instant.parse("2026-12-05T10:00:00Z"), null, null);
    }

    @Test
    void openAlertsHaveTheirHandling() throws Exception {
        when(service.openAlerts()).thenReturn(List.of(new FleetAlert("1.0", ALERT, "MB-2026-042", 1L,
                "LOW_BATTERY", "WARNING", "LIBRARY_HUB", "Low battery (12%)", "ACKNOWLEDGED")));

        mvc.perform(get("/alerts").param("status", "open"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].alertType").value("LOW_BATTERY"))
                .andExpect(jsonPath("$[0].zoneId").value("LIBRARY_HUB"))
                .andExpect(jsonPath("$[0].handling").value("ACKNOWLEDGED"));
    }

    @Test
    void acknowledgingAnUnknownAlertIs404() throws Exception {
        when(service.acknowledge(ALERT)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "no"));

        mvc.perform(post("/alerts/{id}/acknowledge", ALERT))
                .andExpect(status().isNotFound());
    }

    @Test
    void openingATicketReturns201() throws Exception {
        when(service.open(eq("MB-2026-042"), eq(null), eq("Brakes"), eq(FLEET_OPERATOR), eq("op-1")))
                .thenReturn(ticket());

        mvc.perform(post("/maintenance-tickets").contentType(MediaType.APPLICATION_JSON).content("""
                        {"bikeId": "MB-2026-042", "reason": "Brakes", "actorRole": "FLEET_OPERATOR", "actorId": "op-1"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("T-0001"))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void ticketWithAnInvalidBikeIdIsABadRequest() throws Exception {
        mvc.perform(post("/maintenance-tickets").contentType(MediaType.APPLICATION_JSON).content("""
                        {"bikeId": "bike-42", "actorRole": "FLEET_OPERATOR"}
                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ticketsCanBeFilteredByStatus() throws Exception {
        when(service.tickets(TicketStatus.OPEN)).thenReturn(List.of(ticket()));

        mvc.perform(get("/maintenance-tickets").param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ticketId").value(TICKET.toString()));
    }

    @Test
    void breakdownReturns201() throws Exception {
        when(service.reportBreakdown(eq("MB-2026-042"), eq("rider-7"), any())).thenReturn(ticket());

        mvc.perform(post("/bikes/{id}/breakdown", "MB-2026-042").contentType(MediaType.APPLICATION_JSON).content("""
                        {"actorId": "rider-7", "reason": "Chain broke"}
                        """))
                .andExpect(status().isCreated());
    }
}
