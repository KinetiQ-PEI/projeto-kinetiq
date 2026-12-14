package pt.ua.kinetiq.fleet.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Lê os papéis do realm do token do Keycloak ({@code realm_access.roles}) e transforma-os em
 * authorities do Spring ({@code ROLE_FLEET_OPERATOR}, ...).
 *
 * <p>Só ficam os papéis que existem em {@link ActorRole}; os papéis internos do Keycloak
 * ({@code offline_access}, {@code default-roles-kinetiq}, ...) são ignorados.
 */
public class KeycloakRealmRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    public static final String ROLE_PREFIX = "ROLE_";

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        List<ActorRole> roles = actorRoles(jwt);
        // Nunca conceder acesso por um dos papéis de um token ambíguo.
        if (roles.size() != 1) {
            return List.of();
        }
        return List.of(new SimpleGrantedAuthority(ROLE_PREFIX + roles.getFirst().name()));
    }

    static List<ActorRole> actorRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return Arrays.stream(ActorRole.values())
                .filter(role -> roles.contains(role.name()))
                .toList();
    }
}
