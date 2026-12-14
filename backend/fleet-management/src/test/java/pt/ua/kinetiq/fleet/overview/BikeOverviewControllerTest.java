package pt.ua.kinetiq.fleet.overview;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;
import pt.ua.kinetiq.fleet.security.SecurityConfig;
import pt.ua.kinetiq.fleet.security.TestJwt;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BikeOverviewController.class)
@Import(SecurityConfig.class)
class BikeOverviewControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BikeOverviewRepository repository;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static BikeSummary bike(String id, BikeState state, Integer battery, String zone) {
        return new BikeSummary(id, state, Instant.parse("2026-12-01T10:00:00Z"), battery, 12.5,
                40.6443, -8.6488, zone, zone == null ? null : "Library Hub",
                Instant.parse("2026-12-01T10:05:00Z"), 0);
    }

    @Test
    void listsAllBikesWithTheirSummary() throws Exception {
        when(repository.findAll(null, null)).thenReturn(List.of(
                bike("MB-2026-001", BikeState.AVAILABLE, 87, "LIBRARY_HUB"),
                bike("MB-2026-002", BikeState.IN_USE, null, null)));

        mvc.perform(get("/bikes").with(TestJwt.as(ActorRole.FLEET_OPERATOR, "operator-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].bikeId").value("MB-2026-001"))
                .andExpect(jsonPath("$[0].state").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].batteryLevel").value(87))
                .andExpect(jsonPath("$[0].zoneCode").value("LIBRARY_HUB"))
                .andExpect(jsonPath("$[0].zoneName").value("Library Hub"))
                .andExpect(jsonPath("$[0].openTickets").value(0))
                .andExpect(jsonPath("$[1].batteryLevel").doesNotExist());
    }

    @Test
    void filtersByStateAndZone() throws Exception {
        when(repository.findAll(BikeState.IN_MAINTENANCE, "LIBRARY_HUB"))
                .thenReturn(List.of(bike("MB-2026-003", BikeState.IN_MAINTENANCE, 40, "LIBRARY_HUB")));

        mvc.perform(get("/bikes").param("state", "IN_MAINTENANCE").param("zone", "library_hub")
                        .with(TestJwt.as(ActorRole.FLEET_OPERATOR, "operator-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].state").value("IN_MAINTENANCE"));

        verify(repository).findAll(BikeState.IN_MAINTENANCE, "LIBRARY_HUB");
    }

    @Test
    void unknownStateIsBadRequest() throws Exception {
        mvc.perform(get("/bikes").param("state", "BROKEN")
                        .with(TestJwt.as(ActorRole.FLEET_OPERATOR, "operator-1")))
                .andExpect(status().isBadRequest());

        verify(repository, never()).findAll(any(), any());
    }

    @Test
    void listWithoutTokenReturns401() throws Exception {
        mvc.perform(get("/bikes"))
                .andExpect(status().isUnauthorized());

        verify(repository, never()).findAll(any(), any());
    }

    @Test
    void technicianAndAnalystCanListTheFleet() throws Exception {
        when(repository.findAll(null, null)).thenReturn(List.of(bike("MB-2026-001", BikeState.AVAILABLE, 87, "LIBRARY_HUB")));

        mvc.perform(get("/bikes").with(TestJwt.as(ActorRole.MAINTENANCE_TECHNICIAN, "tech-uuid")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/bikes").with(TestJwt.as(ActorRole.FLEET_ANALYST, "analyst-uuid")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void riderCannotListTheFleet() throws Exception {
        mvc.perform(get("/bikes").with(TestJwt.as(ActorRole.RIDER, "rider-17")))
                .andExpect(status().isForbidden());

        verify(repository, never()).findAll(any(), any());
    }

    @Test
    void tokenWithRiderAndOperatorRolesCannotListTheFleet() throws Exception {
        mvc.perform(get("/bikes")
                        .with(TestJwt.withRealmRoles("rider-17", "RIDER", "FLEET_OPERATOR")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Token must carry exactly one KinetiQ role"))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("RIDER", "FLEET_OPERATOR")));

        verify(repository, never()).findAll(any(), any());
    }
}
