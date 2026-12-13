package pt.ua.kinetiq.fleet.performance;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import pt.ua.kinetiq.fleet.lifecycle.events.BikeStateEventPublisher;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Testes de concorrência e de desempenho da API (KIQ-52), por HTTP a sério contra o serviço completo
 * e um PostgreSQL + PostGIS num contentor. Corre com {@code mvn verify} (precisa de Docker).
 *
 * <p>Concorrência: vários pedidos ao mesmo tempo sobre o mesmo recurso. Só um pode ganhar; os outros têm
 * de receber 409 (nunca 500) e os dados ficam consistentes (vista v_invariant_violations vazia).
 *
 * <p>Desempenho (RNF 3 da MS2): pelo menos 95% dos pedidos de leitura síncronos (estado da bicicleta,
 * KPIs) respondem em menos de 200 ms com carga nominal. Aqui: frota de 205 bicicletas, 5 000 viagens
 * na última semana e 10 clientes em paralelo. O limite é configurável por -Dperf.p95.max.ms
 * ou PERF_P95_MAX_MS (a propriedade prevalece); 0 mede sem impor o limite no CI.
 * O relatório fica em target/kiq52-performance.md em ambos os modos.
 *
 * <p>Os tokens são simulados: o JwtDecoder é substituído e lê "PAPEL.id" do próprio token. O resto da
 * cadeia de segurança (papéis, regras por caminho) é a real.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class ApiConcurrencyAndPerformanceIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    private static final String BIKE = "MB-2026-001";
    private static final long DEFAULT_P95_LIMIT_MS = 200;

    @MockitoBean
    private BikeStateEventPublisher kafkaPublisher;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() {
        // Token "PAPEL.id" -> JWT no formato do Keycloak (papel em realm_access.roles, id no sub).
        // Separador "." porque o Spring só aceita no Bearer letras, dígitos e -._~+/ (com ":" dava 401).
        when(jwtDecoder.decode(anyString())).thenAnswer(inv -> {
            String[] parts = inv.<String>getArgument(0).split("\\.", 2);
            return Jwt.withTokenValue(inv.getArgument(0))
                    .header("alg", "none")
                    .subject(parts[1])
                    .claim("realm_access", Map.of("roles", List.of(parts[0])))
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(300))
                    .build();
        });
        jdbc.execute("""
                SET session_replication_role = replica;
                DELETE FROM trips;
                DELETE FROM maintenance_tickets;
                DELETE FROM alerts;
                DELETE FROM bike_state_transitions;
                DELETE FROM bike_positions;
                DELETE FROM bikes WHERE bike_id LIKE 'MB-2027-%';
                UPDATE bikes SET state = 'AVAILABLE';
                SET session_replication_role = origin;
                """);
    }

    // ---------- Concorrência ----------

    @Test
    void twentyRidersOnTheSameBikeOnlyOneGetsIt() throws Exception {
        List<Integer> statuses = concurrently(20, i ->
                post("/bikes/" + BIKE + "/transitions", "RIDER.rider-" + i, "{\"event\": \"START_TRIP\"}"));

        assertThat(statuses).filteredOn(s -> s == 200).hasSize(1);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(19);
        assertThat(openTrips(BIKE)).isEqualTo(1);
        assertThat(violations()).isEmpty();
    }

    @Test
    void tenOperatorsOpeningATicketForTheSameAlertCreateOnlyOne() throws Exception {
        UUID alert = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO alerts (alert_id, bike_id, alert_type, severity, occurred_at)
                VALUES (?, ?, 'LOW_BATTERY', 'WARNING', now())
                """, alert, BIKE);
        String body = "{\"bikeId\": \"" + BIKE + "\", \"alertId\": \"" + alert + "\", \"reason\": \"Low battery\"}";

        List<Integer> statuses = concurrently(10, i -> post("/maintenance-tickets", "FLEET_OPERATOR.op-" + i, body));

        assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
        assertThat(statuses).allMatch(s -> s == 201 || s == 409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM maintenance_tickets WHERE alert_id = ?",
                Integer.class, alert)).isEqualTo(1);
        assertThat(state(BIKE)).isEqualTo("IN_MAINTENANCE");
        assertThat(violations()).isEmpty();
    }

    @Test
    void twoTechniciansClaimingTheSameTicketOnlyOneGetsIt() throws Exception {
        UUID ticket = jdbc.queryForObject("""
                INSERT INTO maintenance_tickets (bike_id, source, severity, title)
                VALUES (?, 'OPERATOR', 'WARNING', 'Brakes') RETURNING ticket_id
                """, UUID.class, BIKE);

        List<Integer> statuses = concurrently(2, i ->
                post("/maintenance-tickets/" + ticket + "/claim", "MAINTENANCE_TECHNICIAN.tech-" + i, null));

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(jdbc.queryForObject("SELECT status FROM maintenance_tickets WHERE ticket_id = ?",
                String.class, ticket)).isEqualTo("CLAIMED");
    }

    @Test
    void tripsOnDifferentBikesDoNotBlockEachOther() throws Exception {
        List<String> bikes = List.of("MB-2026-001", "MB-2026-002", "MB-2026-003", "MB-2026-004", "MB-2026-005");
        int cycles = 10;

        List<Integer> statuses = concurrently(bikes.size(), i -> {
            String bike = bikes.get(i);
            String token = "RIDER.rider-" + i;
            int ok = 0;
            for (int c = 0; c < cycles; c++) {
                ok += post("/bikes/" + bike + "/transitions", token, "{\"event\": \"START_TRIP\"}") == 200 ? 1 : 0;
                ok += post("/bikes/" + bike + "/transitions", token, "{\"event\": \"END_TRIP\"}") == 200 ? 1 : 0;
            }
            return ok;
        });

        assertThat(statuses).allMatch(ok -> ok == 2 * cycles);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM trips WHERE ended_at IS NOT NULL", Integer.class))
                .isEqualTo(bikes.size() * cycles);
        assertThat(violations()).isEmpty();
    }

    // ---------- Desempenho (RNF 3) ----------

    @Test
    void readRequestsMeetTheLatencyTargetUnderNominalLoad() throws Exception {
        long p95LimitMs = p95LimitMs();
        seedFleet(200, 5_000);
        String token = "FLEET_OPERATOR.op-1";
        List<String> endpoints = List.of(
                "/bikes/" + BIKE + "/state",
                "/bikes",
                "/bikes/" + BIKE + "/transitions",
                "/fleet/summary",
                "/fleet/kpis",
                "/zones",
                "/zones/stats");

        // Aquecimento: JIT, pool de ligações, planos das consultas.
        for (int i = 0; i < 3; i++) {
            for (String e : endpoints) {
                assertThat(get(e, token)).isEqualTo(200);
            }
        }

        int clients = 10;
        int requestsPerClient = 70;
        Map<String, List<Long>> latencies = new ConcurrentHashMap<>();
        long started = System.nanoTime();
        concurrently(clients, c -> {
            for (int r = 0; r < requestsPerClient; r++) {
                String endpoint = endpoints.get((c + r) % endpoints.size());
                long t0 = System.nanoTime();
                int status = get(endpoint, token);
                long ms = (System.nanoTime() - t0) / 1_000_000;
                assertThat(status).isEqualTo(200);
                latencies.computeIfAbsent(endpoint, k -> Collections.synchronizedList(new ArrayList<>())).add(ms);
            }
            return 0;
        });
        double seconds = (System.nanoTime() - started) / 1e9;

        List<Long> all = latencies.values().stream().flatMap(List::stream).sorted().toList();
        writeReport(latencies, all, clients, clients * requestsPerClient / seconds, p95LimitMs);

        assertThat(all).hasSize(clients * requestsPerClient);
        if (p95LimitMs > 0) {
            assertThat(percentile(all, 95)).as("p95 of all read requests (ms)").isLessThan(p95LimitMs);
            latencies.forEach((endpoint, values) -> assertThat(percentile(sorted(values), 95))
                    .as("p95 of %s (ms)", endpoint).isLessThan(p95LimitMs));
        }
    }

    // ---------- Dados ----------

    /** Frota extra (MB-2027-xxx) com posição, e viagens terminadas espalhadas pela última semana. */
    private void seedFleet(int bikes, int trips) {
        jdbc.update("""
                INSERT INTO bikes (bike_id, serial_number, model, home_zone_id)
                SELECT format('MB-2027-%s', lpad(g::text, 3, '0')), format('KQ-2027-%s', lpad(g::text, 3, '0')),
                       'KinetiQ City e-bike', (SELECT zone_id FROM zones WHERE code = 'LIBRARY_HUB')
                  FROM generate_series(1, ?) g
                """, bikes);
        jdbc.update("""
                INSERT INTO bike_positions (bike_id, location, speed_kmh, battery_level, odometer_km, zone_id, recorded_at)
                SELECT b.bike_id, p.pt, 0, 20 + (random() * 80)::int, random() * 500,
                       (SELECT zone_id FROM zones z WHERE z.zone_id = zone_for_point(p.pt)), now()
                  FROM bikes b
                 CROSS JOIN LATERAL (SELECT ST_SetSRID(ST_MakePoint(-8.6643 + random() * 0.021,
                                                                   40.6325 + random() * 0.016), 4326) AS pt) p
                """);
        jdbc.update("""
                INSERT INTO trips (bike_id, rider_id, started_at, ended_at, end_reason, distance_km)
                SELECT b.bike_id, 'rider-' || (g % 50), s.started, s.started + interval '15 minutes', 'RIDER', 2.5
                  FROM generate_series(1, ?) g
                  JOIN LATERAL (SELECT bike_id FROM bikes ORDER BY bike_id OFFSET (g % 205) LIMIT 1) b ON true
                 CROSS JOIN LATERAL (SELECT now() - (g % 168) * interval '1 hour' - interval '1 hour' AS started) s
                """, trips);
        jdbc.execute("ANALYZE");
    }

    // ---------- Ajudas ----------

    @FunctionalInterface
    private interface Client {
        int run(int index) throws Exception;
    }

    /** Corre n clientes ao mesmo tempo (arrancam juntos) e devolve o resultado de cada um. */
    private static List<Integer> concurrently(int n, Client client) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int index = i;
            Callable<Integer> task = () -> {
                start.await();
                return client.run(index);
            };
            futures.add(pool.submit(task));
        }
        start.countDown();
        List<Integer> results = new ArrayList<>();
        for (Future<Integer> f : futures) {
            results.add(f.get(120, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return results;
    }

    private int get(String path, String token) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token).GET().build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private int post(String path, String token, String json) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .POST(json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private String state(String bike) {
        return jdbc.queryForObject("SELECT state FROM bikes WHERE bike_id = ?", String.class, bike);
    }

    private int openTrips(String bike) {
        return jdbc.queryForObject("SELECT count(*) FROM trips WHERE bike_id = ? AND ended_at IS NULL",
                Integer.class, bike);
    }

    private List<Map<String, Object>> violations() {
        return jdbc.queryForList("SELECT bike_id, violation, details FROM v_invariant_violations");
    }

    private static List<Long> sorted(List<Long> values) {
        synchronized (values) {
            return values.stream().sorted().toList();
        }
    }

    private static long percentile(List<Long> sortedValues, int p) {
        int index = (int) Math.ceil(p / 100.0 * sortedValues.size()) - 1;
        return sortedValues.get(Math.max(0, index));
    }

    private static long p95LimitMs() {
        String configured = System.getProperty("perf.p95.max.ms");
        if (configured == null) {
            configured = System.getenv("PERF_P95_MAX_MS");
        }
        long limit = configured == null ? DEFAULT_P95_LIMIT_MS : Long.parseLong(configured);
        if (limit < 0) {
            throw new IllegalArgumentException("perf.p95.max.ms / PERF_P95_MAX_MS must be >= 0");
        }
        return limit;
    }

    private static void writeReport(Map<String, List<Long>> latencies, List<Long> all, int clients, double rps,
                                    long p95LimitMs)
            throws IOException {
        Map<String, List<Long>> ordered = new LinkedHashMap<>();
        latencies.keySet().stream().sorted().forEach(k -> ordered.put(k, sorted(latencies.get(k))));
        StringBuilder md = new StringBuilder()
                .append("# KIQ-52 · Desempenho da API de leitura\n\n")
                .append(String.format("%d clientes em paralelo, %d pedidos, %.0f pedidos/s. Objetivo (RNF 3): p95 < %d ms.%n%n",
                        clients, all.size(), rps, DEFAULT_P95_LIMIT_MS))
                .append(p95LimitMs == 0 ? "Limite aplicado nesta execução: informativo (sem assert de latência).\n\n"
                        : String.format("Limite aplicado nesta execução: p95 < %d ms.\n\n", p95LimitMs))
                .append("| Endpoint | Pedidos | p50 (ms) | p95 (ms) | p99 (ms) | máx (ms) |\n|---|---|---|---|---|---|\n");
        ordered.forEach((endpoint, v) -> md.append(String.format("| `GET %s` | %d | %d | %d | %d | %d |%n",
                endpoint, v.size(), percentile(v, 50), percentile(v, 95), percentile(v, 99), v.get(v.size() - 1))));
        md.append(String.format("| **Todos** | %d | %d | %d | %d | %d |%n",
                all.size(), percentile(all, 50), percentile(all, 95), percentile(all, 99), all.get(all.size() - 1)));
        Path out = Path.of("target", "kiq52-performance.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, md);
        System.out.println(md);
    }
}
