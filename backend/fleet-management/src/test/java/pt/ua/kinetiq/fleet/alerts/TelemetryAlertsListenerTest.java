package pt.ua.kinetiq.fleet.alerts;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TelemetryAlertsListenerTest {

    private static final String TELEMETRY = """
            {"schemaVersion":"1.0","eventId":"4b0f3c1e-8f7a-4d7e-9c55-1f0a2b3c4d5e","bikeId":"MB-2026-003",
             "deviceId":"sim-003","timestamp":1796724000000,
             "location":{"latitude":40.6443,"longitude":-8.6488},
             "metrics":{"speed":18.2,"batteryLevel":%d,"odometer":2.41},"status":"IN_USE"}
            """;

    private ZoneLocator zones;
    private AlertPublisher publisher;
    private TelemetryAlertsListener listener;

    @BeforeEach
    void setUp() {
        zones = mock(ZoneLocator.class);
        publisher = mock(AlertPublisher.class);
        AlertRules rules = new AlertRules(Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC),
                Duration.ofMinutes(2), Duration.ofMinutes(1));
        listener = new TelemetryAlertsListener(new ObjectMapper(), zones, rules, publisher);
    }

    @Test
    void looksUpTheZoneOfTheReadingAndPublishesTheAlerts() {
        when(zones.zoneAt(40.6443, -8.6488))
                .thenReturn(Optional.of(new ZoneLocator.ZoneMatch("CONSTRUCTION_SITE", true)));

        listener.onTelemetry(TELEMETRY.formatted(80));

        verify(publisher).publish(argThat(a ->
                a.alertType().equals("UNAUTHORIZED_ZONE") && a.bikeId().equals("MB-2026-003")
                        && a.zoneId().equals("CONSTRUCTION_SITE") && a.timestamp() == 1796724000000L));
    }

    @Test
    void normalTelemetryPublishesNothing() {
        when(zones.zoneAt(anyDouble(), anyDouble())).thenReturn(Optional.empty());

        listener.onTelemetry(TELEMETRY.formatted(80));

        verify(publisher, never()).publish(any());
    }

    @Test
    void oldTelemetryIsIgnoredWithoutLookingUpTheZone() {
        // 2026-12-08T09:50:00Z: 10 minutos antes do relógio do teste
        listener.onTelemetry(TELEMETRY.formatted(80).replace("1796724000000", "1796723400000"));

        verify(zones, never()).zoneAt(anyDouble(), anyDouble());
        verify(publisher, never()).publish(any());
    }

    @Test
    void invalidMessagesAreIgnored() {
        listener.onTelemetry("not json");
        listener.onTelemetry("{\"bikeId\":\"MB-2026-003\"}");

        verify(zones, never()).zoneAt(anyDouble(), anyDouble());
        verify(publisher, never()).publish(any());
    }
}
