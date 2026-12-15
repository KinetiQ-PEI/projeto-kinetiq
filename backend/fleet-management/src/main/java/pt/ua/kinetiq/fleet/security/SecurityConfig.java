package pt.ua.kinetiq.fleet.security;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;

import java.util.Arrays;

/**
 * O serviço é um resource server OAuth2: os pedidos à API precisam de um token JWT do Keycloak
 * (realm {@code kinetiq}) em {@code Authorization: Bearer ...} (RNF08).
 * O endpoint de saúde é público para o healthcheck do contentor.
 *
 * <ul>
 *   <li>Sem token ou com token inválido/expirado → 401.</li>
 *   <li>Token sem papel ou com vários papéis do KinetiQ → 403.</li>
 *   <li>Dashboard (lista da frota, histórico, métricas, zonas, alertas e tickets): só staff;
 *       um rider recebe 403.</li>
 *   <li>Registo de bicicletas: registar e editar só o operador; a ficha (com IMEI) só staff.</li>
 *   <li>Reportar avaria: só o rider. Abrir, aceitar e resolver tickets: o serviço de manutenção
 *       verifica o papel.</li>
 *   <li>O que cada papel pode fazer a uma bicicleta continua a ser decidido pela máquina de estados.</li>
 * </ul>
 */
@Configuration
public class SecurityConfig {

    private static final String[] KINETIQ_ROLES =
            Arrays.stream(ActorRole.values()).map(Enum::name).toArray(String[]::new);

    /** Quem vê a frota toda (dashboard): todos menos o rider. */
    private static final String[] STAFF_ROLES = {
            ActorRole.FLEET_OPERATOR.name(),
            ActorRole.MAINTENANCE_TECHNICIAN.name(),
            ActorRole.FLEET_ANALYST.name(),
            ActorRole.SYSTEM.name()
    };

    /** Quem trata dos alertas: o analista só consulta. */
    private static final String[] OPERATIONS_ROLES = {
            ActorRole.FLEET_OPERATOR.name(),
            ActorRole.MAINTENANCE_TECHNICIAN.name(),
            ActorRole.SYSTEM.name()
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) throws Exception {
        http
                // API sem sessão nem cookies: o token vai em cada pedido, por isso não há CSRF
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**",
                                "/actuator/prometheus").permitAll()
                        .requestMatchers("/error").permitAll()
                        // Dashboard (frota, histórico, métricas, zonas, alertas, tickets): só staff
                        .requestMatchers(HttpMethod.GET, "/bikes", "/bikes/*/transitions",
                                "/fleet/**", "/zones", "/zones/**",
                                "/alerts", "/maintenance-tickets", "/maintenance-tickets/**").hasAnyRole(STAFF_ROLES)
                        // Registo de bicicletas (KIQ-58): a ficha tem o IMEI e quem registou, por isso só staff
                        .requestMatchers(HttpMethod.GET, "/bikes/*").hasAnyRole(STAFF_ROLES)
                        .requestMatchers(HttpMethod.POST, "/bikes").hasRole(ActorRole.FLEET_OPERATOR.name())
                        .requestMatchers(HttpMethod.PATCH, "/bikes/*").hasRole(ActorRole.FLEET_OPERATOR.name())
                        .requestMatchers(HttpMethod.POST, "/alerts/*/acknowledge").hasAnyRole(OPERATIONS_ROLES)
                        .requestMatchers(HttpMethod.POST, "/bikes/*/breakdown").hasRole(ActorRole.RIDER.name())
                        // Estado de uma bicicleta e pedidos de transição: todos os papéis;
                        // o que cada um pode mudar é decidido pela máquina de estados
                        .anyRequest().hasAnyRole(KINETIQ_ROLES))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .accessDeniedHandler(accessDeniedHandler(resolver))
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }

    private static AccessDeniedHandler accessDeniedHandler(HandlerExceptionResolver resolver) {
        var bearerHandler = new BearerTokenAccessDeniedHandler();
        return (request, response, denied) -> {
            bearerHandler.handle(request, response, denied);
            // A recusa ocorre antes do controller. Reutiliza o ProblemDetail do ApiExceptionHandler.
            if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
                var roles = KeycloakRealmRoleConverter.actorRoles(token.getToken());
                if (roles.size() > 1) {
                    resolver.resolveException(request, response, null, new AmbiguousActorRoleException(roles));
                }
            }
        };
    }

    /** Authorities a partir dos papéis do realm; o nome do utilizador autenticado é o {@code sub}. */
    public static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        return converter;
    }
}
