package pt.ua.kinetiq.fleet.telemetry;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static pt.ua.kinetiq.fleet.telemetry.BikePositionRepository.SaveResult.SAVED;
import static pt.ua.kinetiq.fleet.telemetry.BikePositionRepository.SaveResult.STALE;
import static pt.ua.kinetiq.fleet.telemetry.BikePositionRepository.SaveResult.UNKNOWN_BIKE;

/**
 * Testa o SQL do upsert num PostGIS descartável (Testcontainers), com as migrações do Flyway.
 * O contentor é apagado no fim; sem Docker, estes testes são saltados.
 * Cada teste corre numa transação desfeita no fim, por isso não se afetam uns aos outros.
 */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(BikePositionRepository.class)
@Testcontainers(disabledWithoutDocker = true)
class BikePositionRepositoryTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    // Bicicleta registada pela migração V1 (uma das do simulador)
    private static final String BIKE = "MB-2026-001";
    private static final Instant T1 = Instant.parse("2026-12-08T10:00:00Z");
    private static final Instant T2 = T1.plusSeconds(2);

    // Pontos dentro das zonas de exemplo (V2 e V2_1)
    private static final double[] LIBRARY_HUB = {40.6415, -8.6450};
    private static final double[] CONSTRUCTION_SITE = {40.6443, -8.6488};
    private static final double[] OUTSIDE = {40.7000, -8.7000};

    @Autowired
    private BikePositionRepository positions;

    @Autowired
    private JdbcTemplate jdbc;

    private static BikePosition at(double[] point, Instant time, int battery, Double odometer) {
        return new BikePosition(BIKE, point[0], point[1], 12.5, battery, odometer, time);
    }

    private Map<String, Object> row() {
        return jdbc.queryForMap("""
                SELECT ST_Y(p.location) AS latitude, ST_X(p.location) AS longitude, p.speed_kmh,
                       p.battery_level, p.odometer_km, z.code AS zone_code, p.recorded_at
                  FROM bike_positions p
                  LEFT JOIN zones z ON z.zone_id = p.zone_id
                 WHERE p.bike_id = ?
                """, BIKE);
    }

    private static Instant recordedAt(Map<String, Object> row) {
        return ((Timestamp) row.get("recorded_at")).toInstant();
    }

    @Test
    void firstMessageInsertsThePositionWithItsZone() {
        assertThat(positions.save(at(LIBRARY_HUB, T1, 80, 120.5))).isEqualTo(SAVED);

        Map<String, Object> row = row();
        assertThat((double) row.get("latitude")).isEqualTo(LIBRARY_HUB[0]);
        assertThat((double) row.get("longitude")).isEqualTo(LIBRARY_HUB[1]);
        assertThat(((Number) row.get("speed_kmh")).doubleValue()).isEqualTo(12.5);
        assertThat(((Number) row.get("battery_level")).intValue()).isEqualTo(80);
        assertThat((double) row.get("odometer_km")).isEqualTo(120.5);
        assertThat(row.get("zone_code")).isEqualTo("LIBRARY_HUB");
        assertThat(recordedAt(row)).isEqualTo(T1);
    }

    @Test
    void newerMessageReplacesThePositionAndZone() {
        positions.save(at(LIBRARY_HUB, T1, 80, 120.5));

        assertThat(positions.save(at(CONSTRUCTION_SITE, T2, 79, 120.6))).isEqualTo(SAVED);

        Map<String, Object> row = row();
        assertThat(((Number) row.get("battery_level")).intValue()).isEqualTo(79);
        // A zona proibida ganha ao Library Hub, onde está contida (zone_for_point)
        assertThat(row.get("zone_code")).isEqualTo("CONSTRUCTION_SITE");
        assertThat(recordedAt(row)).isEqualTo(T2);
    }

    @Test
    void olderMessageArrivingLateIsIgnored() {
        positions.save(at(CONSTRUCTION_SITE, T2, 79, 120.6));

        assertThat(positions.save(at(LIBRARY_HUB, T1, 80, 120.5))).isEqualTo(STALE);

        Map<String, Object> row = row();
        assertThat(((Number) row.get("battery_level")).intValue()).isEqualTo(79);
        assertThat(row.get("zone_code")).isEqualTo("CONSTRUCTION_SITE");
        assertThat(recordedAt(row)).isEqualTo(T2);
    }

    @Test
    void duplicateMessageChangesNothing() {
        positions.save(at(LIBRARY_HUB, T1, 80, 120.5));

        assertThat(positions.save(at(LIBRARY_HUB, T1, 80, 120.5))).isEqualTo(STALE);
    }

    @Test
    void messageWithoutOdometerKeepsTheLastKnownOdometer() {
        positions.save(at(LIBRARY_HUB, T1, 80, 120.5));

        assertThat(positions.save(at(LIBRARY_HUB, T2, 79, null))).isEqualTo(SAVED);

        Map<String, Object> row = row();
        assertThat((double) row.get("odometer_km")).isEqualTo(120.5);
        assertThat(((Number) row.get("battery_level")).intValue()).isEqualTo(79);
    }

    @Test
    void firstMessageWithoutOdometerLeavesItNull() {
        assertThat(positions.save(at(LIBRARY_HUB, T1, 80, null))).isEqualTo(SAVED);

        assertThat(row().get("odometer_km")).isNull();
    }

    @Test
    void positionOutsideEveryZoneHasNoZone() {
        assertThat(positions.save(at(OUTSIDE, T1, 80, 120.5))).isEqualTo(SAVED);

        assertThat(row().get("zone_code")).isNull();
    }

    @Test
    void unregisteredBikeIsNotSaved() {
        BikePosition unknown = new BikePosition("MB-2026-999", LIBRARY_HUB[0], LIBRARY_HUB[1], 10.0, 50, 1.0, T1);

        assertThat(positions.save(unknown)).isEqualTo(UNKNOWN_BIKE);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM bike_positions WHERE bike_id = 'MB-2026-999'",
                Integer.class)).isZero();
    }

    @Test
    void positionShowsUpInTheBikeOverview() {
        positions.save(at(LIBRARY_HUB, T1, 80, 120.5));

        Map<String, Object> overview = jdbc.queryForMap(
                "SELECT battery_level, zone_code, position_at FROM v_bike_overview WHERE bike_id = ?", BIKE);
        assertThat(((Number) overview.get("battery_level")).intValue()).isEqualTo(80);
        assertThat(overview.get("zone_code")).isEqualTo("LIBRARY_HUB");
        assertThat(((Timestamp) overview.get("position_at")).toInstant()).isEqualTo(T1);
    }
}
