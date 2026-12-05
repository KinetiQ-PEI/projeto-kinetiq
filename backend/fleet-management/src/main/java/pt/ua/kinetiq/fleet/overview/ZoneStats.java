package pt.ua.kinetiq.fleet.overview;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Bicicletas de uma zona por estado (tabela "Zones" do Overview). As retiradas não contam.
 * Os nomes dos campos são os estados, como o frontend já os usa.
 */
public record ZoneStats(
        String zoneId,
        @JsonProperty("AVAILABLE") long available,
        @JsonProperty("IN_USE") long inUse,
        @JsonProperty("IN_MAINTENANCE") long inMaintenance
) {
}
