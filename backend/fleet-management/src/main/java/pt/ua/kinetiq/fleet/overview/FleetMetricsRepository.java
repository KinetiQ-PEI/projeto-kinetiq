package pt.ua.kinetiq.fleet.overview;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Consultas de leitura das métricas da frota (KIQ-50), sobre as tabelas e vistas da V2__fleet_data_model.sql.
 */
@Repository
public class FleetMetricsRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public FleetMetricsRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Número de bicicletas por estado, com os quatro estados sempre presentes. */
    public Map<BikeState, Long> countByState() {
        Map<BikeState, Long> counts = new EnumMap<>(BikeState.class);
        for (BikeState state : BikeState.values()) {
            counts.put(state, 0L);
        }
        jdbc.query("SELECT state, bikes FROM v_fleet_state_counts", rs -> {
            counts.put(BikeState.valueOf(rs.getString("state")), rs.getLong("bikes"));
        });
        return counts;
    }

    /** Viagens em curso agora, viagens em curso há 24 horas e duração média dos últimos 7 dias. */
    public FleetKpis kpis() {
        return jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM trips WHERE ended_at IS NULL) AS active_now,
                       (SELECT count(*) FROM trips
                         WHERE started_at <= now() - INTERVAL '1 day'
                           AND (ended_at IS NULL OR ended_at > now() - INTERVAL '1 day')) AS active_yesterday,
                       (SELECT round(avg(extract(EPOCH FROM ended_at - started_at)) / 60)
                          FROM trips WHERE ended_at >= now() - INTERVAL '7 days') AS avg_minutes
                """, new MapSqlParameterSource(), (rs, row) -> {
            long now = rs.getLong("active_now");
            long yesterday = rs.getLong("active_yesterday");
            int avg = rs.getInt("avg_minutes");
            return new FleetKpis(now, now - yesterday, rs.wasNull() ? null : avg);
        });
    }

    /** Todas as zonas, das maiores (área de operação) para as mais específicas, e por código. */
    public List<Zone> zones() {
        return jdbc.query("""
                SELECT code, name, kind,
                       ST_YMin(area) AS south, ST_XMin(area) AS west, ST_YMax(area) AS north, ST_XMax(area) AS east
                  FROM zones
                 ORDER BY CASE kind WHEN 'OPERATING_AREA' THEN 0 WHEN 'HUB' THEN 1 ELSE 2 END, code
                """, (rs, row) -> new Zone(
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("kind"),
                new Zone.Bounds(rs.getDouble("south"), rs.getDouble("west"),
                        rs.getDouble("north"), rs.getDouble("east"))));
    }

    /**
     * Bicicletas por zona e estado, a partir da última posição de cada bicicleta. Só hubs e zonas
     * proibidas: a área de operação contém tudo e não é uma linha útil na tabela. Zonas sem bicicletas
     * aparecem a zero.
     */
    public List<ZoneStats> zoneStats() {
        return jdbc.query("""
                SELECT z.code,
                       count(*) FILTER (WHERE b.state = 'AVAILABLE')      AS available,
                       count(*) FILTER (WHERE b.state = 'IN_USE')         AS in_use,
                       count(*) FILTER (WHERE b.state = 'IN_MAINTENANCE') AS in_maintenance
                  FROM zones z
                  LEFT JOIN bike_positions p ON p.zone_id = z.zone_id
                  LEFT JOIN bikes b ON b.bike_id = p.bike_id
                 WHERE z.kind <> 'OPERATING_AREA'
                 GROUP BY z.code
                 ORDER BY z.code
                """, (rs, row) -> new ZoneStats(
                rs.getString("code"),
                rs.getLong("available"),
                rs.getLong("in_use"),
                rs.getLong("in_maintenance")));
    }
}
