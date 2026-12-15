package pt.ua.kinetiq.telemetry.processing;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import pt.ua.kinetiq.telemetry.validation.RejectionReason;
import pt.ua.kinetiq.telemetry.validation.TelemetryValidator;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TelemetryProcessorTest {

    private static final String RAW = "telemetry.device.raw";
    private static final String PROCESSED = "telemetry.device.processed";
    private static final String PREFIX = "kinetiq/bikes/";

    static final String VALID_EVENT = """
            {"schemaVersion":"1.0","eventId":"3f1c2b9e-8d4a-4e6f-9b1a-2c3d4e5f6a7b","bikeId":"MB-2026-001",
             "deviceId":"simulator-MB-2026-001","timestamp":1796000000000,
             "location":{"latitude":40.6405,"longitude":-8.6538},
             "metrics":{"speed":18.5,"batteryLevel":77,"odometer":2.41},"status":"IN_USE"}""";

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, byte[]> kafkaTemplate = mock(KafkaTemplate.class);
    private TelemetryProcessor processor;
    private final SimpleMeterRegistry metrics = new SimpleMeterRegistry();

    @BeforeEach
    void setUp() {
        TelemetryValidator validator = new TelemetryValidator(new ObjectMapper(), PREFIX);
        processor = new TelemetryProcessor(validator, kafkaTemplate, PROCESSED, PREFIX, metrics);
        when(kafkaTemplate.send(anyString(), anyString(), any(byte[].class)))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
    }

    private static ConsumerRecord<String, byte[]> record(String key, String value) {
        return new ConsumerRecord<>(RAW, 0, 0L, key, value.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void sendsAValidMessageToProcessedKeyedByBikeIdWithTheSamePayload() throws Exception {
        ConsumerRecord<String, byte[]> record = record(PREFIX + "MB-2026-001/telemetry", VALID_EVENT);

        processor.process(record);

        verify(kafkaTemplate).send(PROCESSED, "MB-2026-001", record.value());
        assertThat(metrics.counter("kinetiq.telemetry.processed").count()).isEqualTo(1);
    }

    @Test
    void throwsWithTheReasonForAnInvalidMessage() {
        ConsumerRecord<String, byte[]> record = record(PREFIX + "MB-2026-001/telemetry", "{not json");

        assertThatThrownBy(() -> processor.process(record))
                .isInstanceOfSatisfying(TelemetryRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(RejectionReason.INVALID_JSON));
        verify(kafkaTemplate, never()).send(anyString(), anyString(), any(byte[].class));
    }

    @Test
    void ignoresMessagesThatAreNotBikeTelemetry() throws Exception {
        processor.process(record("heartbox/heart/bpm", "72"));
        processor.process(record("heartbox/sensor/thermal", "36.42"));

        verify(kafkaTemplate, never()).send(anyString(), anyString(), any(byte[].class));
    }

    @Test
    void ignoresMessagesWithoutKey() throws Exception {
        processor.process(new ConsumerRecord<>(RAW, 0, 0L, null, VALID_EVENT.getBytes(StandardCharsets.UTF_8)));

        verify(kafkaTemplate, never()).send(anyString(), anyString(), any(byte[].class));
    }
}
