package pt.ua.kinetiq.fleet.overview;

import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;

import java.time.Instant;

/**
 * Uma linha da lista de bicicletas (página Bikes e mapa), lida da vista v_bike_overview.
 * Os campos da posição ficam a null enquanto a bicicleta não tiver enviado telemetria.
 */
public record BikeSummary(
        String bikeId,
        BikeState state,
        Instant stateChangedAt,
        Integer batteryLevel,
        Double speedKmh,
        Double latitude,
        Double longitude,
        String zoneCode,
        String zoneName,
        Instant positionAt,
        long openTickets
) {
}
