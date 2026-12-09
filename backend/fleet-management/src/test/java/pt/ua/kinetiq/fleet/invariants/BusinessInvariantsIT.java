package pt.ua.kinetiq.fleet.invariants;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import pt.ua.kinetiq.fleet.lifecycle.events.BikeStateEventPublisher;
import pt.ua.kinetiq.fleet.lifecycle.service.BikeLifecycleService;
import pt.ua.kinetiq.fleet.maintenance.MaintenanceService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.FLEET_OPERATOR;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.RIDER;
import static pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent.END_TRIP;
import static pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent.RETIRE;
import static pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent.START_TRIP;

/**
 * Invariantes de negócio e consistência transacional (KIQ-51), contra um PostgreSQL + PostGIS real
 * com as migrações do Flyway. Corre com {@code mvn verify} (precisa de Docker).
 *
 * <p>Duas partes: (1) os fluxos do serviço deixam sempre os dados consistentes, também quando falham
 * a meio ou correm ao mesmo tempo; (2) a base de dados recusa escritas diretas que partam as regras
 * (V4__business_invariants.sql). No fim de cada fluxo, a vista v_invariant_violations tem de estar vazia.
 */
@SpringBootTest
@Testcontainers
class BusinessInvariantsIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    private static final String BIKE = "MB-2026-001";

    /** Sem Kafka nos testes: o evento de mudança de estado não é enviado. */
    @MockitoBean
    private BikeStateEventPublisher kafkaPublisher;

    @Autowired
    private BikeLifecycleService lifecycle;

    @Autowired
    private MaintenanceService maintenance;

    @Autowired
    private JdbcTemplate jdbc;

    /** Volta ao estado inicial (5 bicicletas AVAILABLE, sem viagens nem histórico), sem disparar triggers. */
    @BeforeEach
    void resetData() {
        jdbc.execute("""
                SET session_replication_role = replica;
                DELETE FROM trips;
                DELETE FROM maintenance_tickets;
                DELETE FROM alerts;
                DELETE FROM bike_state_transitions;
                UPDATE bikes SET state = 'AVAILABLE';
                SET session_replication_role = origin;
                """);
    }

    // ---------- 1. Os fluxos do serviço mantêm os invariantes ----------

    @Test
    void aTripOpensAndClosesWithTheBikeState() {
        lifecycle.applyEvent(BIKE, START_TRIP, RIDER, "rider-1", null);
        assertThat(state()).isEqualTo("IN_USE");
        assertThat(openTrips()).isEqualTo(1);

        lifecycle.applyEvent(BIKE, END_TRIP, RIDER, "rider-1", null);
        assertThat(state()).isEqualTo("AVAILABLE");
        assertThat(openTrips()).isZero();
        assertThat(violations()).isEmpty();
    }

    @Test
    void endingATripWithAnOpenTicketGoesToMaintenanceInOneTransaction() {
        lifecycle.applyEvent(BIKE, START_TRIP, RIDER, "rider-1", null);
        maintenance.open(BIKE, null, "Brakes", FLEET_OPERATOR, "op-1");
        assertThat(state()).isEqualTo("IN_USE"); // em uso não vai diretamente para manutenção

        lifecycle.applyEvent(BIKE, END_TRIP, RIDER, "rider-1", null);

        assertThat(state()).isEqualTo("IN_MAINTENANCE");
        assertThat(lastEvents(2)).containsExactly("SEND_TO_MAINTENANCE", "END_TRIP");
        assertThat(jdbc.queryForObject("SELECT end_reason FROM trips WHERE bike_id = ?", String.class, BIKE))
                .isEqualTo("MAINTENANCE");
        assertThat(violations()).isEmpty();
    }

    @Test
    void aBreakdownEndsTheTripAndSendsTheBikeToMaintenance() {
        lifecycle.applyEvent(BIKE, START_TRIP, RIDER, "rider-1", null);

        maintenance.reportBreakdown(BIKE, "rider-1", "Chain broke");

        assertThat(state()).isEqualTo("IN_MAINTENANCE");
        assertThat(openTrips()).isZero();
        assertThat(violations()).isEmpty();
    }

    @Test
    void aFailureHalfwayRollsBackTheWholeTransition() {
        // Dados já estragados: uma viagem aberta numa bicicleta AVAILABLE (só possível sem triggers).
        jdbc.execute("""
                SET session_replication_role = replica;
                INSERT INTO trips (bike_id, rider_id, started_at) VALUES ('MB-2026-001', 'ghost', now());
                SET session_replication_role = origin;
                """);

        // O START_TRIP muda o estado e depois falha a abrir a viagem (já existe uma aberta).
        assertThatThrownBy(() -> lifecycle.applyEvent(BIKE, START_TRIP, RIDER, "rider-1", null))
                .isInstanceOf(RuntimeException.class);

        // Nada ficou a meio: o estado e o histórico voltaram atrás.
        assertThat(state()).isEqualTo("AVAILABLE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bike_state_transitions WHERE bike_id = ?",
                Integer.class, BIKE)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM trips WHERE rider_id = 'rider-1'", Integer.class))
                .isZero();
    }

    @Test
    void twoRidersStartingTheSameBikeAtOnceOnlyOneWins() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Throwable> failures = Collections.synchronizedList(new ArrayList<>());
        ExecutorService pool = Executors.newFixedThreadPool(2);
        for (String rider : List.of("rider-a", "rider-b")) {
            pool.submit(() -> {
                try {
                    start.await();
                    lifecycle.applyEvent(BIKE, START_TRIP, RIDER, rider, null);
                } catch (Throwable e) {
                    failures.add(e);
                }
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();

        assertThat(failures).hasSize(1);
        assertThat(state()).isEqualTo("IN_USE");
        assertThat(openTrips()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bike_state_transitions WHERE bike_id = ?",
                Integer.class, BIKE)).isEqualTo(1);
        assertThat(violations()).isEmpty();
    }

    // ---------- 2. A base de dados recusa escritas que partam as regras ----------

    @Test
    void aBikeCannotBeInUseWithoutATrip() {
        assertRejected(() -> jdbc.update("UPDATE bikes SET state = 'IN_USE' WHERE bike_id = ?", BIKE),
                "open trip");
        assertThat(state()).isEqualTo("AVAILABLE");
    }

    @Test
    void aTripCannotBeOpenOnABikeThatIsNotInUse() {
        assertRejected(() -> jdbc.update(
                "INSERT INTO trips (bike_id, rider_id, started_at) VALUES (?, 'rider-1', now())", BIKE),
                "open trip");
        assertThat(openTrips()).isZero();
    }

    @Test
    void aRetiredBikeStaysRetired() {
        lifecycle.applyEvent(BIKE, RETIRE, FLEET_OPERATOR, "op-1", "Frame cracked");

        assertRejected(() -> jdbc.update("UPDATE bikes SET state = 'AVAILABLE' WHERE bike_id = ?", BIKE),
                "retired");
        assertThat(state()).isEqualTo("RETIRED");
    }

    @Test
    void theHistoryMustContinueFromTheCurrentState() {
        lifecycle.applyEvent(BIKE, START_TRIP, RIDER, "rider-1", null);

        // Uma transição que "salta" de AVAILABLE, quando a última deixou a bicicleta IN_USE.
        assertRejected(() -> jdbc.update("""
                INSERT INTO bike_state_transitions
                       (id, bike_id, from_state, to_state, event, actor_role, occurred_at)
                VALUES (?, ?, 'AVAILABLE', 'IN_MAINTENANCE', 'SEND_TO_MAINTENANCE', 'SYSTEM', now() + interval '1 second')
                """, UUID.randomUUID(), BIKE), "previous one ended");
    }

    @Test
    void anAlertHasAtMostOneUnresolvedTicket() {
        UUID alert = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO alerts (alert_id, bike_id, alert_type, severity, occurred_at)
                VALUES (?, ?, 'LOW_BATTERY', 'WARNING', now())
                """, alert, BIKE);
        String ticket = """
                INSERT INTO maintenance_tickets (bike_id, alert_id, source, severity, title)
                VALUES (?, ?, 'RULE', 'WARNING', 'Low battery')
                """;
        jdbc.update(ticket, BIKE, alert);

        assertRejected(() -> jdbc.update(ticket, BIKE, alert), "uq_tickets_one_unresolved_per_alert");
    }

    @Test
    void theCheckViewFindsBrokenData() {
        jdbc.execute("""
                SET session_replication_role = replica;
                UPDATE bikes SET state = 'IN_USE' WHERE bike_id = 'MB-2026-002';
                SET session_replication_role = origin;
                """);

        assertThat(violations()).extracting(v -> v.get("violation"))
                .containsExactly("IN_USE_WITHOUT_ONE_OPEN_TRIP");
    }

    // ---------- Ajudas ----------

    private String state() {
        return jdbc.queryForObject("SELECT state FROM bikes WHERE bike_id = ?", String.class, BIKE);
    }

    private int openTrips() {
        return jdbc.queryForObject("SELECT count(*) FROM trips WHERE bike_id = ? AND ended_at IS NULL",
                Integer.class, BIKE);
    }

    private List<String> lastEvents(int n) {
        return jdbc.queryForList("""
                SELECT event FROM bike_state_transitions WHERE bike_id = ? ORDER BY occurred_at DESC LIMIT ?
                """, String.class, BIKE, n);
    }

    private List<Map<String, Object>> violations() {
        return jdbc.queryForList("SELECT bike_id, violation, details FROM v_invariant_violations");
    }

    private static void assertRejected(Runnable write, String messagePart) {
        assertThatThrownBy(write::run)
                .satisfies(e -> assertThat(NestedExceptionUtils.getMostSpecificCause(e).getMessage())
                        .contains(messagePart));
    }
}
