package pt.ua.kinetiq.fleet.telemetry;

import java.time.Instant;

/**
 * Uma leitura de telemetria de telemetry.device.processed (docs/schemas/telemetry-schema.json), com os
 * campos que vão para a tabela bike_positions.
 *
 * @param odometerKm opcional no schema: null quando a mensagem não o traz
 * @param recordedAt o {@code timestamp} da mensagem (quando a bicicleta fez a leitura)
 */
public record BikePosition(String bikeId, double latitude, double longitude, double speedKmh,
                           int batteryLevel, Double odometerKm, Instant recordedAt) {
}
