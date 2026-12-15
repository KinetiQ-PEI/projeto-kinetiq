package pt.ua.kinetiq.fleet.maintenance;

import java.time.Instant;
import java.util.UUID;

/**
 * Um ticket de manutenção, como a API o devolve (mesmo formato do mock do frontend,
 * frontend/web/src/data/mock/maintenance.js). {@code assignedToName} fica a null até o nome vir do Keycloak.
 */
public record MaintenanceTicket(
        UUID ticketId,
        String code,
        String bikeId,
        UUID alertId,
        TicketSource source,
        String severity,
        String title,
        String details,
        TicketStatus status,
        String assignedTo,
        String assignedToName,
        TicketResolution resolution,
        String resolutionNotes,
        Instant openedAt,
        Instant claimedAt,
        Instant resolvedAt
) {
}
