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

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FleetMetricsController.class)
@Import(SecurityConfig.class)
class FleetMetricsControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FleetMetricsRepository repository;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void summaryCountsEveryStateAndAddsUpTheTotal() throws Exception {
        Map<BikeState, Long> counts = new EnumMap<>(BikeState.class);
        counts.put(BikeState.AVAILABLE, 3L);
        counts.put(BikeState.IN_USE, 1L);
        counts.put(BikeState.IN_MAINTENANCE, 1L);
        counts.put(BikeState.RETIRED, 0L);
        when(repository.countByState()).thenReturn(counts);

        mvc.perform(get("/fleet/summary").with(TestJwt.as(ActorRole.FLEET_ANALYST, "analyst-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Campus Aveiro corporate fleet"))
                .andExpect(jsonPath("$.registeredBikes").value(5))
                .andExpect(jsonPath("$.byStatus.AVAILABLE").value(3))
                .andExpect(jsonPath("$.byStatus.RETIRED").value(0));
    }

    @Test
    void kpisKeepAnEmptyAverageAsNull() throws Exception {
        when(repository.kpis()).thenReturn(new FleetKpis(2, -1, null));

        mvc.perform(get("/fleet/kpis").with(TestJwt.as(ActorRole.FLEET_ANALYST, "analyst-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeTrips").value(2))
                .andExpect(jsonPath("$.activeTripsDeltaVsYesterday").value(-1))
                .andExpect(jsonPath("$.avgTripMinutes").doesNotExist());
    }

    @Test
    void zonesHaveCodeKindAndBounds() throws Exception {
        when(repository.zones()).thenReturn(List.of(new Zone("LIBRARY_HUB", "Library Hub", "HUB",
                new Zone.Bounds(40.6405, -8.6538, 40.6485, -8.6433))));

        mvc.perform(get("/zones").with(TestJwt.as(ActorRole.FLEET_ANALYST, "analyst-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].zoneId").value("LIBRARY_HUB"))
                .andExpect(jsonPath("$[0].kind").value("HUB"))
                .andExpect(jsonPath("$[0].bounds.south").value(40.6405))
                .andExpect(jsonPath("$[0].bounds.east").value(-8.6433));
    }

    @Test
    void zoneStatsUseTheStateNamesAsKeys() throws Exception {
        when(repository.zoneStats()).thenReturn(List.of(new ZoneStats("STATION_HUB", 2, 1, 0)));

        mvc.perform(get("/zones/stats").with(TestJwt.as(ActorRole.FLEET_ANALYST, "analyst-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].zoneId").value("STATION_HUB"))
                .andExpect(jsonPath("$[0].AVAILABLE").value(2))
                .andExpect(jsonPath("$[0].IN_USE").value(1))
                .andExpect(jsonPath("$[0].IN_MAINTENANCE").value(0));
    }

    @Test
    void riderCannotSeeFleetMetrics() throws Exception {
        mvc.perform(get("/fleet/summary").with(TestJwt.as(ActorRole.RIDER, "rider-17")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/zones/stats"))
                .andExpect(status().isUnauthorized());
    }
}
