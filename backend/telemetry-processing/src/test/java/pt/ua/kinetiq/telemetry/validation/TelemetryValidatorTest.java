package pt.ua.kinetiq.telemetry.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import pt.ua.kinetiq.telemetry.validation.ValidationResult.Rejected;
import pt.ua.kinetiq.telemetry.validation.ValidationResult.Valid;

import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class TelemetryValidatorTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PREFIX = "kinetiq/bikes/";
    private static final String BIKE = "MB-2026-001";
    private static final String KEY = PREFIX + BIKE + "/telemetry";

    private final TelemetryValidator validator = new TelemetryValidator(MAPPER, PREFIX);

    /** Uma mensagem como as que o simulador publica. */
    private static ObjectNode validEvent() {
        ObjectNode event = MAPPER.createObjectNode();
        event.put("schemaVersion", "1.0");
        event.put("eventId", "3f1c2b9e-8d4a-4e6f-9b1a-2c3d4e5f6a7b");
        event.put("bikeId", BIKE);
        event.put("deviceId", "simulator-" + BIKE);
        event.put("timestamp", 1_796_000_000_000L);
        ObjectNode location = event.putObject("location");
        location.put("latitude", 40.6405);
        location.put("longitude", -8.6538);
        ObjectNode metrics = event.putObject("metrics");
        metrics.put("speed", 18.5);
        metrics.put("batteryLevel", 77);
        metrics.put("odometer", 2.41);
        event.put("status", "IN_USE");
        return event;
    }

    /** Muda um campo da mensagem válida; o caminho é do tipo "metrics.batteryLevel". */
    private static ObjectNode with(String path, Object value) {
        ObjectNode event = validEvent();
        parentOf(event, path).set(fieldOf(path), MAPPER.valueToTree(value));
        return event;
    }

    /** Tira um campo da mensagem válida. */
    private static ObjectNode without(String path) {
        ObjectNode event = validEvent();
        parentOf(event, path).remove(fieldOf(path));
        return event;
    }

    private static ObjectNode parentOf(ObjectNode event, String path) {
        int dot = path.lastIndexOf('.');
        return dot < 0 ? event : (ObjectNode) event.get(path.substring(0, dot));
    }

    private static String fieldOf(String path) {
        return path.substring(path.lastIndexOf('.') + 1);
    }

    private ValidationResult validate(JsonNode event) {
        return validator.validate(KEY, event.toString().getBytes(StandardCharsets.UTF_8));
    }

    private ValidationResult validate(String payload) {
        return validator.validate(KEY, payload.getBytes(StandardCharsets.UTF_8));
    }

    private static void assertRejected(ValidationResult result, RejectionReason reason, String detailFragment) {
        assertThat(result).isInstanceOfSatisfying(Rejected.class, rejected -> {
            assertThat(rejected.reason()).isEqualTo(reason);
            assertThat(rejected.detail()).contains(detailFragment);
        });
    }

    // ---------- válidas ----------

    @Test
    void acceptsAMessageFromTheSimulator() {
        assertThat(validate(validEvent())).isEqualTo(new Valid(BIKE));
    }

    @Test
    void acceptsAMessageWithoutTheOptionalFields() {
        ObjectNode event = validEvent();
        event.remove("deviceId");
        ((ObjectNode) event.get("metrics")).remove("odometer");

        assertThat(validate(event)).isEqualTo(new Valid(BIKE));
    }

    static Stream<Arguments> limits() {
        return Stream.of(
                arguments("metrics.batteryLevel", 0),
                arguments("metrics.batteryLevel", 100),
                arguments("metrics.speed", 0),
                arguments("metrics.speed", 60),
                arguments("location.latitude", -90),
                arguments("location.latitude", 90),
                arguments("location.longitude", -180),
                arguments("location.longitude", 180));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @MethodSource("limits")
    void acceptsValuesOnTheLimits(String path, Object value) {
        assertThat(validate(with(path, value))).isEqualTo(new Valid(BIKE));
    }

    // ---------- JSON mal formado ----------

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"", "   ", "isto não é JSON", "{\"bikeId\": \"MB-2026-001\"", "{} lixo no fim"})
    void rejectsMalformedJson(String payload) {
        assertRejected(validate(payload), RejectionReason.INVALID_JSON, "");
    }

    @Test
    void rejectsAnEmptyOrMissingPayload() {
        assertRejected(validator.validate(KEY, null), RejectionReason.INVALID_JSON, "empty");
        assertRejected(validator.validate(KEY, new byte[0]), RejectionReason.INVALID_JSON, "empty");
    }

    @Test
    void rejectsRepeatedFields() {
        String payload = validEvent().toString().replaceFirst("\\{", "{\"bikeId\":\"MB-2026-999\",");

        assertRejected(validate(payload), RejectionReason.INVALID_JSON, "bikeId");
    }

    @Test
    void rejectsJsonThatIsNotAnObject() {
        // Ex.: uma leitura da HeartBox ("72") publicada por engano num tópico de bicicleta
        assertRejected(validate("72"), RejectionReason.SCHEMA_VIOLATION, "object");
    }

    // ---------- campos obrigatórios ----------

    @ParameterizedTest(name = "sem {0}")
    @ValueSource(strings = {"schemaVersion", "eventId", "bikeId", "timestamp", "location", "metrics", "status",
            "location.latitude", "location.longitude", "metrics.speed", "metrics.batteryLevel"})
    void rejectsAMissingRequiredField(String path) {
        assertRejected(validate(without(path)), RejectionReason.SCHEMA_VIOLATION, fieldOf(path));
    }

    // ---------- valores fora do contrato ----------

    static Stream<Arguments> invalidValues() {
        return Stream.of(
                // bikeId no formato MB-AAAA-NNN
                arguments("bikeId", "MB-26-001"),
                arguments("bikeId", "MB-2026-01"),
                arguments("bikeId", "MB-2026-0001"),
                arguments("bikeId", "mb-2026-001"),
                arguments("bikeId", "XX-2026-001"),
                arguments("bikeId", " MB-2026-001"),
                arguments("bikeId", 2026001),
                // bateria: inteiro entre 0 e 100
                arguments("metrics.batteryLevel", -1),
                arguments("metrics.batteryLevel", 101),
                arguments("metrics.batteryLevel", 50.5),
                arguments("metrics.batteryLevel", "50"),
                // velocidade entre 0 e 60 km/h
                arguments("metrics.speed", -0.1),
                arguments("metrics.speed", 60.1),
                arguments("metrics.speed", "18.5"),
                // latitude e longitude válidas
                arguments("location.latitude", -90.1),
                arguments("location.latitude", 90.1),
                arguments("location.longitude", -180.1),
                arguments("location.longitude", 180.1),
                arguments("location.latitude", "40.64"),
                // resto do schema
                arguments("metrics.odometer", -1),
                arguments("timestamp", -1),
                arguments("timestamp", "2026-12-08T10:00:00Z"),
                arguments("eventId", "não-é-um-uuid"),
                arguments("status", "BROKEN"),
                arguments("schemaVersion", 1.0));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @MethodSource("invalidValues")
    void rejectsAValueOutsideTheContract(String path, Object value) {
        assertRejected(validate(with(path, value)), RejectionReason.SCHEMA_VIOLATION, fieldOf(path));
    }

    /**
     * O JSON Schema aceita 77.0 como inteiro, mas quem lê o processed não: os alertas exigem um inteiro e o
     * InfluxDB recusa um float num field inteiro. Os campos "integer" do schema têm de vir escritos como inteiros.
     */
    @ParameterizedTest(name = "{0} = {1}")
    @MethodSource("integralDecimals")
    void rejectsADecimalInAnIntegerField(String path, Object value) {
        assertRejected(validate(with(path, value)), RejectionReason.SCHEMA_VIOLATION, "$." + path);
    }

    static Stream<Arguments> integralDecimals() {
        return Stream.of(
                arguments("metrics.batteryLevel", 77.0),
                arguments("timestamp", 1.796e12));
    }

    @Test
    void showsTheJsonPathOfTheProblem() {
        assertRejected(validate(with("metrics.batteryLevel", 150)), RejectionReason.SCHEMA_VIOLATION,
                "$.metrics.batteryLevel");
        assertRejected(validate(with("extra", 1)), RejectionReason.SCHEMA_VIOLATION, "$: property 'extra'");
    }

    @ParameterizedTest(name = "campo a mais em {0}")
    @ValueSource(strings = {"extra", "location.altitude", "metrics.temperature"})
    void rejectsFieldsThatAreNotInTheSchema(String path) {
        assertRejected(validate(with(path, 1)), RejectionReason.SCHEMA_VIOLATION, fieldOf(path));
    }

    @Test
    void listsEveryProblemOfTheMessage() {
        ObjectNode event = with("metrics.batteryLevel", 150);
        ((ObjectNode) event.get("metrics")).put("speed", 99);

        ValidationResult result = validate(event);

        assertRejected(result, RejectionReason.SCHEMA_VIOLATION, "batteryLevel");
        assertRejected(result, RejectionReason.SCHEMA_VIOLATION, "speed");
    }

    // ---------- coerência com o tópico MQTT ----------

    @Test
    void rejectsABikeIdThatIsNotTheOneInTheMqttTopic() {
        ValidationResult result = validator.validate(PREFIX + "MB-2026-002/telemetry",
                validEvent().toString().getBytes(StandardCharsets.UTF_8));

        assertRejected(result, RejectionReason.BIKE_ID_MISMATCH, "MB-2026-002");
    }

    @Test
    void comparesOnlyTheTopicSegmentAfterThePrefix() {
        ValidationResult result = validator.validate(PREFIX + BIKE,
                validEvent().toString().getBytes(StandardCharsets.UTF_8));

        assertThat(result).isEqualTo(new Valid(BIKE));
    }
}
