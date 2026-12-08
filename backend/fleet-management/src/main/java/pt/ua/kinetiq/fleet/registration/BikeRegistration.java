package pt.ua.kinetiq.fleet.registration;

import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;

import java.time.Instant;

/**
 * Ficha de uma bicicleta (GET /bikes/{bikeId}): dados de registo e estado atual.
 * {@code homeHub} é o código da zona (ex.: LIBRARY_HUB), como no resto da API.
 */
public record BikeRegistration(
        String bikeId,
        String serialNumber,
        String imei,
        String model,
        String homeHub,
        BikeState state,
        Instant stateChangedAt,
        Instant registeredAt,
        String registeredBy
) {
}
