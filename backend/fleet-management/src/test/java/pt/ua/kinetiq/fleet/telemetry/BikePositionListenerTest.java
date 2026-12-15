package pt.ua.kinetiq.fleet.telemetry;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BikePositionListenerTest {

    private static final String VALID = """
            {"schemaVersion":"1.0","eventId":"6f1c2a3b-4d5e-4f60-8a7b-9c0d1e2f3a4b","bikeId":"MB-2026-001",
             "deviceId":"dev-1","timestamp":1796724000000,
             "location":{"latitude":40.6415,"longitude":-8.645},
             "metrics":{"speed":12.5,"batteryLevel":80,"odometer":120.5},"status":"IN_USE"}
            """;

    private BikePositionRepository positions;
    private BikePositionListener listener;
    private final SimpleMeterRegistry metrics = new SimpleMeterRegistry();

    @BeforeEach
    void setUp() {
        positions = mock(BikePositionRepository.class);
        when(positions.save(any())).thenReturn(BikePositionRepository.SaveResult.SAVED);
        listener = new BikePositionListener(new ObjectMapper(), positions, metrics);
    }

    private BikePosition saved() {
        ArgumentCaptor<BikePosition> captor = ArgumentCaptor.forClass(BikePosition.class);
        verify(positions).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void validMessageIsSavedWithAllFields() {
        listener.onTelemetry(VALID);

        assertThat(saved()).isEqualTo(new BikePosition("MB-2026-001", 40.6415, -8.645, 12.5, 80, 120.5,
                Instant.ofEpochMilli(1796724000000L)));
    }

    @Test
    void messageWithoutOdometerIsSavedWithNullOdometer() {
        listener.onTelemetry(VALID.replace(",\"odometer\":120.5", ""));

        assertThat(saved().odometerKm()).isNull();
    }

    @Test
    void integerSpeedAndCoordinatesAreAccepted() {
        listener.onTelemetry(VALID.replace("12.5", "12").replace("-8.645", "-8"));

        BikePosition position = saved();
        assertThat(position.speedKmh()).isEqualTo(12.0);
        assertThat(position.longitude()).isEqualTo(-8.0);
    }

    @Test
    void brokenJsonIsIgnored() {
        listener.onTelemetry("{not json");

        verify(positions, never()).save(any());
        assertThat(metrics.counter("kinetiq.fleet.position.discarded", "reason", "invalid_payload").count())
                .isEqualTo(1);
    }

    @Test
    void messageWithoutBatteryIsIgnored() {
        listener.onTelemetry(VALID.replace("\"batteryLevel\":80,", ""));

        verify(positions, never()).save(any());
    }

    @Test
    void messageWithFractionalBatteryIsIgnored() {
        listener.onTelemetry(VALID.replace("\"batteryLevel\":80", "\"batteryLevel\":80.5"));

        verify(positions, never()).save(any());
    }

    @Test
    void messageWithoutLocationIsIgnored() {
        listener.onTelemetry(VALID.replace("\"location\":{\"latitude\":40.6415,\"longitude\":-8.645},", ""));

        verify(positions, never()).save(any());
    }

    @Test
    void unregisteredBikeDoesNotStopTheListener() {
        when(positions.save(any())).thenReturn(BikePositionRepository.SaveResult.UNKNOWN_BIKE);

        listener.onTelemetry(VALID);
        listener.onTelemetry(VALID);

        verify(positions, times(2)).save(any());
    }

    @Test
    void staleMessageDoesNotStopTheListener() {
        when(positions.save(any())).thenReturn(BikePositionRepository.SaveResult.STALE);

        listener.onTelemetry(VALID);

        verify(positions).save(any());
    }
}
