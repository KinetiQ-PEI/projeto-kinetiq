package pt.ua.kinetiq.telemetry.validation;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.PathType;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import pt.ua.kinetiq.telemetry.validation.ValidationResult.Rejected;
import pt.ua.kinetiq.telemetry.validation.ValidationResult.Valid;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Valida uma mensagem de telemetry.device.raw contra docs/schemas/telemetry-schema.json.
 *
 * <p>Três passos, por esta ordem:
 * <ol>
 *   <li>o payload é JSON bem formado ({@link RejectionReason#INVALID_JSON});</li>
 *   <li>cumpre o schema: campos obrigatórios, bikeId MB-AAAA-NNN, bateria 0–100, velocidade 0–60 km/h,
 *       latitude/longitude, ... ({@link RejectionReason#SCHEMA_VIOLATION}). Os campos {@code integer} têm de vir
 *       escritos como inteiros: o JSON Schema aceita {@code 77.0}, mas os alertas e o InfluxDB não;</li>
 *   <li>o bikeId é o do tópico MQTT de origem ({@link RejectionReason#BIKE_ID_MISMATCH}).</li>
 * </ol>
 *
 * <p>Sem Spring, para se testar à parte. Pode ser usado por várias threads ao mesmo tempo.
 */
public class TelemetryValidator {

    /** O schema é copiado de docs/schemas para o classpath pelo pom.xml. */
    static final String SCHEMA_RESOURCE = "/schemas/telemetry-schema.json";

    private final ObjectReader reader;
    private final JsonSchema schema;
    /** Caminhos (JSON Pointer) dos campos "type": "integer" do schema, ex.: /metrics/batteryLevel. */
    private final List<String> integerFields;
    private final String bikeKeyPrefix;

    /**
     * @param bikeKeyPrefix início da chave Kafka (tópico MQTT) antes do bikeId, ex.: {@code kinetiq/bikes/}
     */
    public TelemetryValidator(ObjectMapper objectMapper, String bikeKeyPrefix) {
        // "Bem formado" inclui não ter lixo depois do JSON nem campos repetidos (o Jackson aceita ambos por omissão)
        this.reader = objectMapper.reader()
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
        this.schema = loadSchema();
        this.integerFields = integerFieldsOf(schema.getSchemaNode(), "");
        this.bikeKeyPrefix = bikeKeyPrefix;
    }

    private static JsonSchema loadSchema() {
        // Mensagens em inglês, iguais em qualquer máquina (senão dependiam da língua do sistema),
        // com caminhos do tipo $.metrics.batteryLevel
        SchemaValidatorsConfig config = SchemaValidatorsConfig.builder()
                .locale(Locale.ENGLISH)
                .pathType(PathType.JSON_PATH)
                .build();
        try (InputStream in = TelemetryValidator.class.getResourceAsStream(SCHEMA_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Schema not found on the classpath: " + SCHEMA_RESOURCE);
            }
            return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7).getSchema(in, config);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + SCHEMA_RESOURCE, e);
        }
    }

    private static List<String> integerFieldsOf(JsonNode schemaNode, String pointer) {
        List<String> fields = new ArrayList<>();
        if ("integer".equals(schemaNode.path("type").asText())) {
            fields.add(pointer);
        }
        schemaNode.path("properties").properties()
                .forEach(p -> fields.addAll(integerFieldsOf(p.getValue(), pointer + "/" + p.getKey())));
        return fields;
    }

    /**
     * @param key     chave Kafka da mensagem, ou seja, o tópico MQTT (ex.: {@code kinetiq/bikes/MB-2026-001/telemetry})
     * @param payload valor da mensagem, tal como chegou
     */
    public ValidationResult validate(String key, byte[] payload) {
        if (payload == null || payload.length == 0) {
            return new Rejected(RejectionReason.INVALID_JSON, "Payload is empty");
        }

        JsonNode event;
        try {
            event = reader.readTree(payload);
        } catch (JsonProcessingException e) {
            return new Rejected(RejectionReason.INVALID_JSON, e.getOriginalMessage());
        } catch (IOException e) {
            return new Rejected(RejectionReason.INVALID_JSON, e.getMessage());
        }
        if (event == null || event.isMissingNode()) {
            // Só espaços em branco
            return new Rejected(RejectionReason.INVALID_JSON, "Payload is empty");
        }

        Set<ValidationMessage> problems = schema.validate(event);
        if (!problems.isEmpty()) {
            String detail = problems.stream().map(ValidationMessage::getMessage).collect(Collectors.joining("; "));
            return new Rejected(RejectionReason.SCHEMA_VIOLATION, detail);
        }
        for (String field : integerFields) {
            JsonNode value = event.at(field);
            if (!value.isMissingNode() && !value.isIntegralNumber()) {
                return new Rejected(RejectionReason.SCHEMA_VIOLATION,
                        "$" + field.replace('/', '.') + ": integer expected, found " + value);
            }
        }

        String bikeId = event.get("bikeId").asText();
        String topicBikeId = bikeIdInTopic(key);
        if (!bikeId.equals(topicBikeId)) {
            return new Rejected(RejectionReason.BIKE_ID_MISMATCH,
                    "bikeId " + bikeId + " does not match the MQTT topic " + key + " (" + topicBikeId + ")");
        }
        return new Valid(bikeId);
    }

    /** O segmento do tópico logo a seguir ao prefixo: kinetiq/bikes/<b>MB-2026-001</b>/telemetry. */
    private String bikeIdInTopic(String key) {
        if (key == null || !key.startsWith(bikeKeyPrefix)) {
            return null;
        }
        String rest = key.substring(bikeKeyPrefix.length());
        int slash = rest.indexOf('/');
        return slash < 0 ? rest : rest.substring(0, slash);
    }
}
