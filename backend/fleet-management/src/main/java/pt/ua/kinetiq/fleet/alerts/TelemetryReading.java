package pt.ua.kinetiq.fleet.alerts;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Optional;

/**
 * Os campos de uma mensagem de telemetry.device.processed (docs/schemas/telemetry-schema.json) de que
 * as regras de alerta precisam.
 */
public record TelemetryReading(String bikeId, long timestamp, double latitude, double longitude, int batteryLevel) {

    /** Lê a mensagem; vazio se faltar algum dos campos usados pelas regras. */
    public static Optional<TelemetryReading> from(JsonNode event) {
        JsonNode bikeId = event.path("bikeId");
        JsonNode timestamp = event.path("timestamp");
        JsonNode latitude = event.path("location").path("latitude");
        JsonNode longitude = event.path("location").path("longitude");
        JsonNode battery = event.path("metrics").path("batteryLevel");
        if (!bikeId.isTextual() || !timestamp.isIntegralNumber() || !latitude.isNumber()
                || !longitude.isNumber() || !battery.isIntegralNumber()) {
            return Optional.empty();
        }
        return Optional.of(new TelemetryReading(bikeId.asText(), timestamp.asLong(), latitude.asDouble(),
                longitude.asDouble(), battery.asInt()));
    }
}
