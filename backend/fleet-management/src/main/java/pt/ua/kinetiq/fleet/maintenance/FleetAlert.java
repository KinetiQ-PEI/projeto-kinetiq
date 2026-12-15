package pt.ua.kinetiq.fleet.maintenance;

import java.util.UUID;

/**
 * Um alerta, no formato FleetAlertEvent (docs/schemas/alert-schema.json) mais o estado de tratamento:
 * {@code handling} = OPEN, ACKNOWLEDGED (alguém já o viu) ou TICKET_OPEN (há um ticket por resolver).
 */
public record FleetAlert(
        String schemaVersion,
        UUID alertId,
        String bikeId,
        long timestamp,
        String alertType,
        String severity,
        String zoneId,
        String details,
        String handling
) {
}
