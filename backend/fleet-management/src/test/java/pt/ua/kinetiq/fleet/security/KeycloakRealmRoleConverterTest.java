package pt.ua.kinetiq.fleet.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakRealmRoleConverterTest {

    private final KeycloakRealmRoleConverter converter = new KeycloakRealmRoleConverter();

    private static Jwt.Builder token() {
        return Jwt.withTokenValue("token").header("alg", "RS256").subject("user-1");
    }

    @Test
    void mapsKinetiqRealmRolesAndIgnoresKeycloakDefaults() {
        Jwt jwt = token()
                .claim("realm_access", Map.of("roles",
                        List.of("offline_access", "MAINTENANCE_TECHNICIAN", "default-roles-kinetiq")))
                .build();

        assertThat(converter.convert(jwt))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_MAINTENANCE_TECHNICIAN");
    }

    @Test
    void tokenWithRiderAndOperatorRolesHasNoAuthorities() {
        Jwt jwt = token()
                .claim("realm_access", Map.of("roles", List.of("RIDER", "FLEET_OPERATOR")))
                .build();

        assertThat(converter.convert(jwt)).isEmpty();
    }

    @Test
    void tokenWithoutRealmAccessHasNoAuthorities() {
        Jwt jwt = token().claim("scope", "openid").build();

        assertThat(converter.convert(jwt)).isEmpty();
    }
}
