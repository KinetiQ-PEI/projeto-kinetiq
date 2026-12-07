package pt.ua.kinetiq.fleet.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;

import java.util.Arrays;

/**
 * O serviço é um resource server OAuth2: cada pedido tem de trazer um token JWT do Keycloak
 * (realm {@code kinetiq}) em {@code Authorization: Bearer ...} (RNF08).
 *
 * <ul>
 *   <li>Sem token ou com token inválido/expirado → 401.</li>
 *   <li>Token sem nenhum papel do KinetiQ → 403.</li>
 *   <li>O que cada papel pode fazer a uma bicicleta continua a ser decidido pela máquina de estados.</li>
 * </ul>
 */
@Configuration
public class SecurityConfig {

    private static final String[] KINETIQ_ROLES =
            Arrays.stream(ActorRole.values()).map(Enum::name).toArray(String[]::new);

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // API sem sessão nem cookies: o token vai em cada pedido, por isso não há CSRF
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/error").permitAll()
                        .anyRequest().hasAnyRole(KINETIQ_ROLES))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }

    /** Authorities a partir dos papéis do realm; o nome do utilizador autenticado é o {@code sub}. */
    public static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        return converter;
    }
}
