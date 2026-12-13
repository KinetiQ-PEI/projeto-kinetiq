package pt.ua.kinetiq.connect.transforms;

import org.apache.kafka.common.config.ConfigException;
import org.apache.kafka.common.record.TimestampType;
import org.apache.kafka.connect.errors.DataException;
import org.apache.kafka.connect.sink.SinkRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FieldToTagTest {

    private final FieldToTag<SinkRecord> transform = new FieldToTag<>();

    @AfterEach
    void tearDown() {
        transform.close();
    }

    private static SinkRecord record(Object value) {
        return new SinkRecord("telemetry.device.processed", 1, null, "MB-2026-001", null, value, 7L,
                42L, TimestampType.CREATE_TIME);
    }

    // Como fica a mensagem do processed depois do Flatten e do ReplaceField
    private static Map<String, Object> telemetry() {
        Map<String, Object> value = new HashMap<>();
        value.put("bikeId", "MB-2026-001");
        value.put("timestamp", 1796724000000L);
        value.put("speed_kmh", 12.5);
        value.put("battery_level", 80L);
        return value;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> valueOf(SinkRecord record) {
        return (Map<String, Object>) record.value();
    }

    @Test
    void movesTheFieldIntoTheTagsMap() {
        transform.configure(Map.of("field", "bikeId", "tag", "bike_id"));

        Map<String, Object> value = valueOf(transform.apply(record(telemetry())));

        assertEquals(Map.of("bike_id", "MB-2026-001"), value.get("tags"));
        assertFalse(value.containsKey("bikeId"), "o campo deixa de ser um field do InfluxDB");
        assertEquals(1796724000000L, value.get("timestamp"));
        assertEquals(12.5, value.get("speed_kmh"));
        assertEquals(80L, value.get("battery_level"));
    }

    @Test
    void tagNameDefaultsToTheFieldName() {
        transform.configure(Map.of("field", "bikeId"));

        Map<String, Object> value = valueOf(transform.apply(record(telemetry())));

        assertEquals(Map.of("bikeId", "MB-2026-001"), value.get("tags"));
    }

    @Test
    void keepsTagsThatAreAlreadyThere() {
        transform.configure(Map.of("field", "bikeId", "tag", "bike_id"));
        Map<String, Object> telemetry = telemetry();
        telemetry.put("tags", Map.of("fleet", "aveiro"));

        Map<String, Object> value = valueOf(transform.apply(record(telemetry)));

        assertEquals(Map.of("fleet", "aveiro", "bike_id", "MB-2026-001"), value.get("tags"));
    }

    @Test
    void nonTextValuesBecomeText() {
        transform.configure(Map.of("field", "bikeId", "tag", "bike_id"));
        Map<String, Object> telemetry = telemetry();
        telemetry.put("bikeId", 7L);

        Map<String, Object> value = valueOf(transform.apply(record(telemetry)));

        assertEquals(Map.of("bike_id", "7"), value.get("tags"));
    }

    @Test
    void keepsTopicKeyOffsetAndTimestampOfTheRecord() {
        transform.configure(Map.of("field", "bikeId", "tag", "bike_id"));

        SinkRecord result = transform.apply(record(telemetry()));

        assertEquals("telemetry.device.processed", result.topic());
        assertEquals(1, result.kafkaPartition());
        assertEquals("MB-2026-001", result.key());
        assertEquals(7L, result.kafkaOffset());
        assertEquals(42L, result.timestamp());
        assertNull(result.valueSchema());
    }

    @Test
    void doesNotChangeTheOriginalValue() {
        transform.configure(Map.of("field", "bikeId", "tag", "bike_id"));
        Map<String, Object> telemetry = telemetry();

        transform.apply(record(telemetry));

        assertEquals("MB-2026-001", telemetry.get("bikeId"));
        assertFalse(telemetry.containsKey("tags"));
    }

    @Test
    void tombstonePassesThrough() {
        transform.configure(Map.of("field", "bikeId"));
        SinkRecord tombstone = record(null);

        assertSame(tombstone, transform.apply(tombstone));
    }

    @Test
    void missingFieldFailsTheRecord() {
        transform.configure(Map.of("field", "bikeId"));
        Map<String, Object> telemetry = telemetry();
        telemetry.remove("bikeId");

        assertThrows(DataException.class, () -> transform.apply(record(telemetry)));
    }

    @Test
    void valueWithSchemaIsNotSupported() {
        transform.configure(Map.of("field", "bikeId"));

        assertThrows(DataException.class, () -> transform.apply(record("not a map")));
    }

    @Test
    void tagsThatAreNotAMapFailTheRecord() {
        transform.configure(Map.of("field", "bikeId"));
        Map<String, Object> telemetry = telemetry();
        telemetry.put("tags", "oops");

        assertThrows(DataException.class, () -> transform.apply(record(telemetry)));
    }

    @Test
    void fieldIsRequired() {
        assertThrows(ConfigException.class, () -> transform.configure(Map.of()));
    }
}
