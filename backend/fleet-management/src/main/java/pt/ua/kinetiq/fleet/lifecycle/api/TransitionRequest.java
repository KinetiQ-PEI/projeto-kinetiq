package pt.ua.kinetiq.fleet.lifecycle.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent;

/**
 * Corpo de POST /bikes/{bikeId}/transitions.
 *
 * <p>O papel e o id de quem pede vêm do token JWT do Keycloak, não do corpo. Se um cliente ainda
 * mandar {@code actorRole}/{@code actorId}, esses campos são ignorados.
 */
public record TransitionRequest(
        @NotNull LifecycleEvent event,
        @Size(max = 500) String reason
) {
}
