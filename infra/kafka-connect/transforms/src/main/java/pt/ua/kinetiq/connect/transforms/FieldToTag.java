package pt.ua.kinetiq.connect.transforms;

import org.apache.kafka.common.config.AbstractConfig;
import org.apache.kafka.common.config.ConfigDef;
import org.apache.kafka.connect.connector.ConnectRecord;
import org.apache.kafka.connect.errors.DataException;
import org.apache.kafka.connect.transforms.Transformation;

import java.util.HashMap;
import java.util.Map;

/**
 * Passa um campo do valor para o mapa {@code tags}, que é de onde o InfluxDB Sink da Confluent tira as
 * tags. Ex.: com {@code field=bikeId} e {@code tag=bike_id},
 *
 * <pre>{"bikeId": "MB-2026-001", "speed_kmh": 12.5}  →  {"tags": {"bike_id": "MB-2026-001"}, "speed_kmh": 12.5}</pre>
 *
 * <p>Sem isto, o bikeId seria só mais um field: as bicicletas ficavam todas na mesma série do
 * InfluxDB, e duas leituras com o mesmo timestamp apagavam-se uma à outra.
 *
 * <p>Só para valores sem schema (JsonConverter com {@code schemas.enable=false}), que é o nosso caso.
 */
public class FieldToTag<R extends ConnectRecord<R>> implements Transformation<R> {

    public static final String FIELD_CONFIG = "field";
    public static final String TAG_CONFIG = "tag";
    static final String TAGS_FIELD = "tags";

    public static final ConfigDef CONFIG_DEF = new ConfigDef()
            .define(FIELD_CONFIG, ConfigDef.Type.STRING, ConfigDef.NO_DEFAULT_VALUE, new ConfigDef.NonEmptyString(),
                    ConfigDef.Importance.HIGH, "Campo do valor que passa a tag (deixa de ser um field).")
            .define(TAG_CONFIG, ConfigDef.Type.STRING, null, ConfigDef.Importance.MEDIUM,
                    "Nome da tag. Por omissão, o nome do campo.");

    private String field;
    private String tag;

    @Override
    public void configure(Map<String, ?> props) {
        AbstractConfig config = new AbstractConfig(CONFIG_DEF, props);
        field = config.getString(FIELD_CONFIG);
        String configuredTag = config.getString(TAG_CONFIG);
        tag = configuredTag == null || configuredTag.isBlank() ? field : configuredTag;
    }

    @Override
    public R apply(R record) {
        if (record.value() == null) {
            return record;
        }
        if (!(record.value() instanceof Map<?, ?> value)) {
            throw new DataException("FieldToTag only supports values without schema (a Map), got "
                    + record.value().getClass().getName());
        }
        Object tagValue = value.get(field);
        if (tagValue == null) {
            throw new DataException("Field '" + field + "' is missing in record from " + record.topic()
                    + "-" + record.kafkaPartition() + " at offset " + offsetOf(record));
        }

        Map<String, Object> updated = new HashMap<>();
        value.forEach((k, v) -> updated.put(String.valueOf(k), v));
        updated.remove(field);
        updated.put(TAGS_FIELD, tagsWith(value.get(TAGS_FIELD), tagValue.toString()));

        return record.newRecord(record.topic(), record.kafkaPartition(), record.keySchema(), record.key(),
                null, updated, record.timestamp());
    }

    private Map<String, Object> tagsWith(Object existing, String tagValue) {
        Map<String, Object> tags = new HashMap<>();
        if (existing instanceof Map<?, ?> existingTags) {
            existingTags.forEach((k, v) -> tags.put(String.valueOf(k), v));
        } else if (existing != null) {
            throw new DataException("Field '" + TAGS_FIELD + "' must be a map, got " + existing.getClass().getName());
        }
        tags.put(tag, tagValue);
        return tags;
    }

    private static String offsetOf(ConnectRecord<?> record) {
        return record instanceof org.apache.kafka.connect.sink.SinkRecord sink
                ? String.valueOf(sink.kafkaOffset()) : "?";
    }

    @Override
    public ConfigDef config() {
        return CONFIG_DEF;
    }

    @Override
    public void close() {
    }
}
