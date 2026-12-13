package pt.ua.kinetiq.gateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

/**
 * O gateway é a primeira barreira (RNF08): um pedido sem token válido do Keycloak (realm {@code kinetiq})
 * leva 401 aqui e nunca chega aos serviços.
 *
 * <ul>
 *   <li>{@code /api/**}: precisa de um token válido (assinatura, issuer e validade). O papel não é
 *       verificado aqui: cada serviço tem as suas regras por papel e volta a validar o token.</li>
 *   <li>{@code /actuator/health}: público, para o healthcheck.</li>
 *   <li>Qualquer outro caminho: recusado.</li>
 * </ul>
 *
 * <p>Sem CORS: o browser fala sempre com a mesma origem (em desenvolvimento o proxy do Vite, em produção
 * o reverse proxy), e a app móvel não é um browser.
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(exchange -> exchange
                        .pathMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        .pathMatchers("/api/**").authenticated()
                        .anyExchange().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .build();
    }
}
