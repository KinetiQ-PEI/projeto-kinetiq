package pt.ua.kinetiq.fleet.alerts;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FleetAlertsListenerTest {

    private static final String ALERT = """
            {"schemaVersion":"1.0","alertId":"6f1c2a9e-0b1d-4c55-9a51-2d0f3b7e8a02","bikeId":"MB-2026-003",
             "timestamp":1796724000000,"alertType":"UNAUTHORIZED_ZONE","severity":"WARNING",
             "zoneId":"CONSTRUCTION_SITE","details":"Entered restricted zone (CONSTRUCTION_SITE)"}
            """;

    private AlertStore store;
    private FleetAlertsListener listener;

    @BeforeEach
    void setUp() {
        store = mock(AlertStore.class);
        listener = new FleetAlertsListener(new ObjectMapper(), store);
    }

    @Test
    void storesTheAlertWithTheOriginalMessage() {
        listener.onAlert(ALERT);

        AlertEvent expected = new AlertEvent("1.0", UUID.fromString("6f1c2a9e-0b1d-4c55-9a51-2d0f3b7e8a02"),
                "MB-2026-003", 1796724000000L, "UNAUTHORIZED_ZONE", "WARNING", "CONSTRUCTION_SITE",
                "Entered restricted zone (CONSTRUCTION_SITE)");
        verify(store).save(eq(expected), eq(ALERT));
    }

    @Test
    void alertsWithoutAZoneAreStoredWithANullZone() {
        String lowBattery = """
                {"schemaVersion":"1.0","alertId":"6f1c2a9e-0b1d-4c55-9a51-2d0f3b7e8a03","bikeId":"MB-2026-003",
                 "timestamp":1796724000000,"alertType":"LOW_BATTERY","severity":"WARNING"}
                """;

        listener.onAlert(lowBattery);

        verify(store).save(argThat(a -> a.zoneId() == null), eq(lowBattery));
    }

    @Test
    void invalidMessagesAreIgnored() {
        listener.onAlert("not json");
        listener.onAlert("{\"bikeId\":\"MB-2026-003\",\"alertType\":\"LOW_BATTERY\"}");
        listener.onAlert(ALERT.replace("\"zoneId\":\"CONSTRUCTION_SITE\",", ""));

        verify(store, never()).save(any(), any());
    }

    @Test
    void alertsRejectedByTheDatabaseAreSkippedWithoutFailing() {
        when(store.save(any(), any())).thenThrow(new DataIntegrityViolationException("unknown bike"));

        assertThatCode(() -> listener.onAlert(ALERT)).doesNotThrowAnyException();
    }
}
