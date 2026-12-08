package pt.ua.kinetiq.fleet.alerts;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.UUID;

/**
 * Mensagem do tópico fleet.alerts (chave = bikeId). Contrato: docs/schemas/alert-schema.json.
 * O {@code zoneId} é opcional e, quando é null, não vai no JSON (o schema não aceita null).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AlertEvent(
        String schemaVersion,
        UUID alertId,
        String bikeId,
        long timestamp,
        String alertType,
        String severity,
        String zoneId,
        String details
) {
    public static final String SCHEMA_VERSION = "1.0";

    public static final String LOW_BATTERY = "LOW_BATTERY";
    public static final String UNAUTHORIZED_ZONE = "UNAUTHORIZED_ZONE";
    public static final String CONNECTION_LOST = "CONNECTION_LOST";

    public static final String INFO = "INFO";
    public static final String WARNING = "WARNING";
    public static final String CRITICAL = "CRITICAL";

    /** Alerta novo, com alertId aleatório. */
    public static AlertEvent of(String bikeId, long timestamp, String alertType, String severity,
                                String zoneId, String details) {
        return new AlertEvent(SCHEMA_VERSION, UUID.randomUUID(), bikeId, timestamp, alertType, severity, zoneId, details);
    }
}
