package pt.ua.kinetiq.fleet.maintenance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;

import java.util.UUID;

/**
 * Corpos dos pedidos de alertas e tickets. Como no POST /transitions, o papel e o id de quem pede vêm
 * no corpo até o Keycloak estar ligado (KIQ-70).
 */
public final class MaintenanceRequests {

    private MaintenanceRequests() {
    }

    /** POST /maintenance-tickets */
    public record OpenTicket(
            @NotBlank @Pattern(regexp = "^MB-\\d{4}-\\d{3}$") String bikeId,
            UUID alertId,
            @Size(max = 500) String reason,
            @NotNull ActorRole actorRole,
            @Size(max = 64) String actorId
    ) {
    }

    /** POST /bikes/{bikeId}/breakdown (o rider) */
    public record Breakdown(
            @NotBlank @Size(max = 64) String actorId,
            @Size(max = 500) String reason
    ) {
    }

    /** POST /maintenance-tickets/{id}/claim */
    public record Claim(
            @NotNull ActorRole actorRole,
            @NotBlank @Size(max = 64) String actorId
    ) {
    }

    /** POST /maintenance-tickets/{id}/resolve */
    public record Resolve(
            @NotNull ActorRole actorRole,
            @NotBlank @Size(max = 64) String actorId,
            @NotNull TicketResolution resolution,
            @Size(max = 2000) String notes
    ) {
    }
}
