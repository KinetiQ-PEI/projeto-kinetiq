package pt.ua.kinetiq.fleet.telemetry;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.sql.Types;

/**
 * Grava a última posição de cada bicicleta na tabela bike_positions (uma linha por bicicleta).
 * Serve o GET /bikes (vista v_bike_overview), o mapa ao vivo e as viagens (TripRecorder).
 */
@Repository
public class BikePositionRepository {

    /** O que aconteceu à leitura. */
    public enum SaveResult {
        /** Gravada: era a primeira da bicicleta ou mais recente do que a que lá estava. */
        SAVED,
        /** Ignorada: já havia uma leitura igual ou mais recente (mensagem repetida ou fora de ordem). */
        STALE,
        /** Ignorada: a bicicleta não está registada na tabela bikes. */
        UNKNOWN_BIKE
    }

    /*
     * Um só comando, sem ler antes, para não haver corridas entre partições:
     * - o SELECT a partir de bikes faz com que uma bicicleta não registada não insira nada (em vez de
     *   rebentar com a chave estrangeira);
     * - a zona vem de zone_for_point (V2_1), que escolhe a mais específica;
     * - o WHERE do ON CONFLICT só atualiza se a leitura for mais recente: as atrasadas e as repetidas
     *   (QoS 1, at-least-once) não fazem nada;
     * - sem odómetro na mensagem, fica o último conhecido (o TripRecorder precisa dele para a distância).
     */
    private static final String UPSERT = """
            INSERT INTO bike_positions AS p
                   (bike_id, location, speed_kmh, battery_level, odometer_km, zone_id, recorded_at, updated_at)
            SELECT b.bike_id, pt.geom, :speed, :battery, :odometer, zone_for_point(pt.geom), :recordedAt, now()
              FROM bikes b
             CROSS JOIN (SELECT ST_SetSRID(ST_MakePoint(:lon, :lat), 4326) AS geom) AS pt
             WHERE b.bike_id = :bikeId
            ON CONFLICT (bike_id) DO UPDATE
               SET location      = EXCLUDED.location,
                   speed_kmh     = EXCLUDED.speed_kmh,
                   battery_level = EXCLUDED.battery_level,
                   odometer_km   = COALESCE(EXCLUDED.odometer_km, p.odometer_km),
                   zone_id       = EXCLUDED.zone_id,
                   recorded_at   = EXCLUDED.recorded_at,
                   updated_at    = now()
             WHERE p.recorded_at < EXCLUDED.recorded_at
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public BikePositionRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public SaveResult save(BikePosition position) {
        int rows = jdbc.update(UPSERT, new MapSqlParameterSource()
                .addValue("bikeId", position.bikeId())
                .addValue("lat", position.latitude())
                .addValue("lon", position.longitude())
                .addValue("speed", position.speedKmh())
                .addValue("battery", position.batteryLevel())
                // com o tipo explícito, o null também funciona (o driver não adivinha o tipo de um null)
                .addValue("odometer", position.odometerKm(), Types.DOUBLE)
                .addValue("recordedAt", Timestamp.from(position.recordedAt())));
        if (rows > 0) {
            return SaveResult.SAVED;
        }
        // Nada gravado: só aqui (caso raro) se pergunta porquê
        return bikeExists(position.bikeId()) ? SaveResult.STALE : SaveResult.UNKNOWN_BIKE;
    }

    private boolean bikeExists(String bikeId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM bikes WHERE bike_id = :bikeId)",
                new MapSqlParameterSource("bikeId", bikeId), Boolean.class));
    }
}
