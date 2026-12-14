package pt.ua.kinetiq.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Rotas do gateway. Os clientes chamam sempre {@code /api/...}; o gateway tira o prefixo e passa o pedido
 * ao serviço, com os mesmos cabeçalhos (incluindo o {@code Authorization}, porque cada serviço volta a
 * validar o token e lê dele o papel e o id de quem pede).
 *
 * <p>Hoje só há o Fleet Management. Um serviço novo (analítica, CO₂) entra com uma rota mais específica
 * antes desta, por exemplo {@code /api/analytics/**}.
 */
@Configuration
public class GatewayRoutes {

    @Bean
    RouteLocator routes(RouteLocatorBuilder builder,
                        @Value("${kinetiq.routes.fleet-management}") String fleetManagement) {
        return builder.routes()
                .route("fleet-management", r -> r.path("/api/**")
                        .filters(f -> f.stripPrefix(1))
                        .uri(fleetManagement))
                .build();
    }
}
