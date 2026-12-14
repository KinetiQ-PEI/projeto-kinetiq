package pt.ua.kinetiq.fleet.security;

import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;

import java.util.List;
import java.util.Map;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/**
 * JWT simulado (spring-security-test) com o mesmo formato do Keycloak: papéis em
 * {@code realm_access.roles} e id em {@code sub}. Passa pelo mesmo conversor que o serviço usa.
 */
public final class TestJwt {

    private TestJwt() {
    }

    public static JwtRequestPostProcessor as(ActorRole role, String subject) {
        return withRealmRoles(subject, role.name());
    }

    public static JwtRequestPostProcessor withRealmRoles(String subject, String... roles) {
        return jwt()
                .jwt(token -> token
                        .subject(subject)
                        .claim("realm_access", Map.of("roles", List.of(roles))))
                .authorities(new KeycloakRealmRoleConverter());
    }
}
