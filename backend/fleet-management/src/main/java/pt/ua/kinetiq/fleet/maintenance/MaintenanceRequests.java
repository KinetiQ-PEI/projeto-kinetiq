package pt.ua.kinetiq.fleet.maintenance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Corpos dos pedidos de alertas e tickets. Como no POST /transitions, o papel e o id de quem pede vêm
 * do token JWT do Keycloak (KIQ-70); se o corpo ainda trouxer {@code actorRole}/{@code actorId}, são ignorados.
 */
public final class MaintenanceRequests {

    private MaintenanceRequests() {
    }

    /** POST /maintenance-tickets */
    public record OpenTicket(
            @NotBlank @Pattern(regexp = "^MB-\\d{4}-\\d{3}$") String bikeId,
            UUID alertId,
            @Size(max = 500) String reason
    ) {
    }

    /** POST /bikes/{bikeId}/breakdown (o rider) */
    public record Breakdown(
            @Size(max = 500) String reason
    ) {
    }

    /** POST /maintenance-tickets/{id}/resolve */
    public record Resolve(
            @NotNull TicketResolution resolution,
            @Size(max = 2000) String notes
    ) {
    }
}
