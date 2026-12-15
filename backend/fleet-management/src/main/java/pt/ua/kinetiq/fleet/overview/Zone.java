package pt.ua.kinetiq.fleet.overview;

/**
 * Uma zona da tabela zones. {@code zoneId} é o código da zona (ex.: LIBRARY_HUB), o mesmo dos alertas.
 * {@code bounds} é o retângulo que contém o polígono, para o mapa do dashboard.
 */
public record Zone(String zoneId, String name, String kind, Bounds bounds) {

    public record Bounds(double south, double west, double north, double east) {
    }
}
