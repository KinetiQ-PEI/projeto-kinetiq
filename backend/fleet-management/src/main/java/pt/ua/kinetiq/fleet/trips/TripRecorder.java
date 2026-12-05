package pt.ua.kinetiq.fleet.trips;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * Abre e fecha viagens na tabela trips (KIQ-72). Chamado pelo BikeLifecycleService, dentro da mesma
 * transação da mudança de estado: se a transição falhar, a viagem também não fica gravada.
 *
 * <p>A bateria, a zona e o odómetro vêm da última posição da bicicleta (bike_positions). Enquanto a
 * telemetria não for gravada (KIQ-67), esses campos ficam a null e a viagem é registada na mesma.
 */
@Component
public class TripRecorder {

    private final NamedParameterJdbcTemplate jdbc;

    public TripRecorder(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** START_TRIP: abre uma viagem. A base de dados garante no máximo uma viagem em curso por bicicleta. */
    public void start(String bikeId, String riderId, Instant at) {
        jdbc.update("""
                INSERT INTO trips (bike_id, rider_id, started_at, battery_start, start_zone_id, odometer_start_km)
                SELECT :bikeId, :riderId, :at, p.battery_level, p.zone_id, p.odometer_km
                  FROM (SELECT 1) AS one
                  LEFT JOIN bike_positions p ON p.bike_id = :bikeId
                """, new MapSqlParameterSource()
                .addValue("bikeId", bikeId)
                .addValue("riderId", riderId)
                .addValue("at", Timestamp.from(at)));
    }

    /**
     * Fecha a viagem em curso da bicicleta. A distância é a diferença do odómetro desde o início.
     *
     * @return quantas viagens fechou: 0 se não havia nenhuma em curso (ex.: bicicleta já em uso antes
     *         deste registo existir), 1 no caso normal
     */
    public int close(String bikeId, Instant at, TripEndReason reason) {
        return jdbc.update("""
                UPDATE trips t
                   SET ended_at      = :at,
                       end_reason    = :reason,
                       battery_end   = p.battery_level,
                       end_zone_id   = p.zone_id,
                       distance_km   = CASE
                                         WHEN p.odometer_km >= t.odometer_start_km
                                         THEN round((p.odometer_km - t.odometer_start_km)::numeric, 3)
                                       END
                  FROM (SELECT 1) AS one
                  LEFT JOIN bike_positions p ON p.bike_id = :bikeId
                 WHERE t.bike_id = :bikeId
                   AND t.ended_at IS NULL
                """, new MapSqlParameterSource()
                .addValue("bikeId", bikeId)
                .addValue("at", Timestamp.from(at))
                .addValue("reason", reason.name()));
    }
}
