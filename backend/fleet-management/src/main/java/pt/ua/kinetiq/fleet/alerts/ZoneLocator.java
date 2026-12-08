package pt.ua.kinetiq.fleet.alerts;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Em que zona está um ponto, com a função zone_for_point (V2_1__data_model_fixes.sql). */
@Repository
public class ZoneLocator {

    /** Zona encontrada: o código (ex.: CONSTRUCTION_SITE) e se é uma zona proibida (kind = RESTRICTED). */
    public record ZoneMatch(String code, boolean restricted) {
    }

    private final NamedParameterJdbcTemplate jdbc;

    public ZoneLocator(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** A zona mais específica onde está o ponto; vazio se estiver fora de todas. */
    public Optional<ZoneMatch> zoneAt(double latitude, double longitude) {
        return jdbc.query("""
                        SELECT code, kind
                          FROM zones
                         WHERE zone_id = zone_for_point(ST_SetSRID(ST_MakePoint(:lon, :lat), 4326))
                        """,
                new MapSqlParameterSource().addValue("lat", latitude).addValue("lon", longitude),
                (rs, row) -> new ZoneMatch(rs.getString("code"), "RESTRICTED".equals(rs.getString("kind"))))
                .stream().findFirst();
    }
}
