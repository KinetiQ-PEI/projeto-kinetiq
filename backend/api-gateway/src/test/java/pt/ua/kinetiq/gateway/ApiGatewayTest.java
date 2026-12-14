package pt.ua.kinetiq.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * O gateway a correr de verdade (Netty, porta aleatória) à frente de um Fleet Management falso: um
 * servidor HTTP do próprio JDK que guarda o último pedido que recebeu. O token é simulado (o
 * ReactiveJwtDecoder é substituído); o resto da cadeia de segurança e as rotas são as reais.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class ApiGatewayTest {

    private static final String VALID_TOKEN = "valid-token";
    private static final String RIDER_TOKEN = "rider-token";

    private static final AtomicReference<String> lastUri = new AtomicReference<>();
    private static final AtomicReference<String> lastAuthorization = new AtomicReference<>();
    private static final AtomicReference<String> lastBody = new AtomicReference<>();
    private static final HttpServer fleetManagement = startFakeFleetManagement();

    private static HttpServer startFakeFleetManagement() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                lastUri.set(exchange.getRequestURI().toString());
                lastAuthorization.set(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION));
                lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                boolean forbiddenRider = "/alerts".equals(exchange.getRequestURI().getPath())
                        && ("Bearer " + RIDER_TOKEN).equals(lastAuthorization.get());
                byte[] body = (forbiddenRider ? "{\"error\":\"forbidden\"}"
                        : "{\"from\":\"fleet-management\"}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
                exchange.sendResponseHeaders(forbiddenRider ? 403 : 200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void routeToFakeFleetManagement(DynamicPropertyRegistry registry) {
        registry.add("kinetiq.routes.fleet-management",
                () -> "http://127.0.0.1:" + fleetManagement.getAddress().getPort());
    }

    @AfterAll
    static void stopFakeFleetManagement() {
        fleetManagement.stop(0);
    }

    @MockitoBean
    private ReactiveJwtDecoder jwtDecoder;

    @Autowired
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        lastUri.set(null);
        lastAuthorization.set(null);
        lastBody.set(null);
        // Qualquer token é inválido, exceto VALID_TOKEN
        when(jwtDecoder.decode(anyString())).thenReturn(Mono.error(new BadJwtException("invalid token")));
        Jwt jwt = Jwt.withTokenValue(VALID_TOKEN)
                .header("alg", "RS256")
                .subject("user-1")
                .claim("realm_access", Map.of("roles", List.of("FLEET_OPERATOR")))
                .build();
        when(jwtDecoder.decode(VALID_TOKEN)).thenReturn(Mono.just(jwt));
        Jwt riderJwt = Jwt.withTokenValue(RIDER_TOKEN)
                .header("alg", "RS256")
                .subject("rider-1")
                .claim("realm_access", Map.of("roles", List.of("RIDER")))
                .build();
        when(jwtDecoder.decode(RIDER_TOKEN)).thenReturn(Mono.just(riderJwt));
    }

    // ---------- Segurança ----------

    @Test
    void healthDoesNotNeedAToken() {
        client.get().uri("/actuator/health")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void requestWithoutTokenIsRejectedBeforeReachingTheService() {
        client.get().uri("/api/bikes")
                .exchange()
                .expectStatus().isUnauthorized();
        assertThat(lastUri.get()).as("the service must not be called").isNull();
    }

    @Test
    void requestWithInvalidTokenIsRejectedBeforeReachingTheService() {
        client.get().uri("/api/bikes")
                .header(HttpHeaders.AUTHORIZATION, "Bearer forged-token")
                .exchange()
                .expectStatus().isUnauthorized();
        assertThat(lastUri.get()).isNull();
    }

    @Test
    void pathsOutsideApiAreRefusedEvenWithAValidToken() {
        client.get().uri("/bikes")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN)
                .exchange()
                .expectStatus().isForbidden();
        assertThat(lastUri.get()).isNull();
    }

    // ---------- Encaminhamento ----------

    @Test
    void validRequestGoesToFleetManagementWithoutTheApiPrefix() {
        client.get().uri("/api/bikes/MB-2026-001/state?role=X")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.from").isEqualTo("fleet-management");

        assertThat(lastUri.get()).isEqualTo("/bikes/MB-2026-001/state?role=X");
        // O serviço recebe o mesmo token, para validar e ler dele o papel e o id
        assertThat(lastAuthorization.get()).isEqualTo("Bearer " + VALID_TOKEN);
    }

    @Test
    void downstreamForbiddenResponseIsPreservedForRider() {
        client.get().uri("/api/alerts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + RIDER_TOKEN)
                .exchange()
                .expectStatus().isForbidden();

        assertThat(lastUri.get()).isEqualTo("/alerts");
        assertThat(lastAuthorization.get()).isEqualTo("Bearer " + RIDER_TOKEN);
    }

    @Test
    void requestBodyIsForwarded() {
        String body = "{\"event\":\"SEND_TO_MAINTENANCE\",\"reason\":\"brake\"}";
        client.post().uri("/api/bikes/MB-2026-001/transitions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange()
                .expectStatus().isOk();

        assertThat(lastUri.get()).isEqualTo("/bikes/MB-2026-001/transitions");
        assertThat(lastBody.get()).isEqualTo(body);
    }
}
