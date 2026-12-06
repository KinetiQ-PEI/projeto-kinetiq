package pt.ua.kinetiq.fleet.overview;

import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;

import java.util.Map;

/**
 * GET /fleet/summary: nome da frota, bicicletas registadas e quantas há em cada estado.
 * {@code byStatus} traz sempre os quatro estados, mesmo os que estão a zero.
 */
public record FleetSummary(String name, long registeredBikes, Map<BikeState, Long> byStatus) {
}
