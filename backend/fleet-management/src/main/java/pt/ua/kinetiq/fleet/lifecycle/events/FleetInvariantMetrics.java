package pt.ua.kinetiq.fleet.lifecycle.events;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;

@Component
@EnableScheduling
public class FleetInvariantMetrics {
    private static final Logger log = LoggerFactory.getLogger(FleetInvariantMetrics.class);

    private final JdbcTemplate jdbc;
    private final AtomicInteger violations = new AtomicInteger();

    public FleetInvariantMetrics(JdbcTemplate jdbc, MeterRegistry registry) {
        this.jdbc = jdbc;
        Gauge.builder("kinetiq.fleet.invariant.violations", violations, AtomicInteger::get)
                .register(registry);
    }

    @Scheduled(fixedDelay = 30_000, initialDelay = 10_000)
    public void refresh() {
        try {
            Integer count = jdbc.queryForObject("SELECT count(*) FROM v_invariant_violations", Integer.class);
            violations.set(count == null ? 0 : count);
        } catch (RuntimeException error) {
            violations.set(-1);
            log.error("Could not check fleet state invariants", error);
        }
    }
}
