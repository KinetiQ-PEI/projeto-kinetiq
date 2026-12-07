package pt.ua.kinetiq.fleet.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthenticatedActorTest {

    /** Converte como o serviço converte um token real do Keycloak. */
    private static JwtAuthenticationToken authenticate(String subject, String... realmRoles) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(subject)
                .claim("realm_access", Map.of("roles", List.of(realmRoles)))
                .build();
        return (JwtAuthenticationToken) SecurityConfig.jwtAuthenticationConverter().convert(jwt);
    }

    @Test
    void roleComesFromRealmRolesAndIdFromSub() {
        AuthenticatedActor actor = AuthenticatedActor.from(
                authenticate("2f1c-uuid", "default-roles-kinetiq", "FLEET_OPERATOR"));

        assertThat(actor.role()).isEqualTo(ActorRole.FLEET_OPERATOR);
        assertThat(actor.id()).isEqualTo("2f1c-uuid");
    }

    @Test
    void serviceAccountOfKinetiqApiActsAsSystem() {
        AuthenticatedActor actor = AuthenticatedActor.from(authenticate("service-account-uuid", "SYSTEM"));

        assertThat(actor.role()).isEqualTo(ActorRole.SYSTEM);
    }

    @Test
    void tokenWithoutKinetiqRoleIsRejected() {
        assertThatThrownBy(() -> AuthenticatedActor.from(authenticate("u", "offline_access")))
                .isInstanceOf(AmbiguousActorRoleException.class);
    }

    @Test
    void tokenWithTwoKinetiqRolesIsRejected() {
        assertThatThrownBy(() -> AuthenticatedActor.from(authenticate("u", "RIDER", "MAINTENANCE_TECHNICIAN")))
                .isInstanceOf(AmbiguousActorRoleException.class);
    }
}
