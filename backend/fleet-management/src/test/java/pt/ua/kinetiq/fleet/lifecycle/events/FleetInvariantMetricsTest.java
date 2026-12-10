package pt.ua.kinetiq.fleet.lifecycle.events;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FleetInvariantMetricsTest {
    @Test
    void reportsViolationsAndMarksDatabaseFailure() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        FleetInvariantMetrics metrics = new FleetInvariantMetrics(jdbc, registry);
        when(jdbc.queryForObject("SELECT count(*) FROM v_invariant_violations", Integer.class))
                .thenReturn(2)
                .thenThrow(new IllegalStateException("database unavailable"));

        metrics.refresh();
        assertThat(registry.get("kinetiq.fleet.invariant.violations").gauge().value()).isEqualTo(2);
        metrics.refresh();
        assertThat(registry.get("kinetiq.fleet.invariant.violations").gauge().value()).isEqualTo(-1);
    }
}
