package pt.ua.kinetiq.fleet.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;

import java.util.Arrays;
import java.util.List;

import static pt.ua.kinetiq.fleet.security.KeycloakRealmRoleConverter.ROLE_PREFIX;

/**
 * Quem fez o pedido, tirado do token: o papel vem dos papéis do realm e o id é o {@code sub}.
 * Substitui o {@code actorRole}/{@code actorId} que antes vinham no corpo do pedido.
 *
 * <p>Cada utilizador tem exatamente um papel do KinetiQ. Se o token trouxer zero ou vários,
 * o pedido é recusado com 403 em vez de se escolher um ao acaso.
 */
public record AuthenticatedActor(ActorRole role, String id) {

    public static AuthenticatedActor from(Authentication authentication) {
        List<ActorRole> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(ROLE_PREFIX))
                .map(authority -> authority.substring(ROLE_PREFIX.length()))
                .flatMap(name -> Arrays.stream(ActorRole.values()).filter(role -> role.name().equals(name)))
                .distinct()
                .toList();
        if (roles.size() != 1) {
            throw new AmbiguousActorRoleException(roles);
        }
        return new AuthenticatedActor(roles.get(0), authentication.getName());
    }
}
