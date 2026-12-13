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
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        List<GrantedAuthority> authorities = roles.stream()
                .map(String::valueOf)
                .filter(KeycloakRealmRoleConverter::isActorRole)
                .distinct()
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority(ROLE_PREFIX + role))
                .toList();
        // Um token com vários papéis não pode passar nas rotas que usam hasAnyRole,
        // mesmo quando um desses papéis é de staff.
        return authorities.size() == 1 ? authorities : List.of();
    }

    private static boolean isActorRole(String name) {
        return Arrays.stream(ActorRole.values()).anyMatch(role -> role.name().equals(name));
    }
}
