package pt.ua.kinetiq.fleet.overview;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Leitura da vista v_bike_overview (V2__fleet_data_model.sql). Só leitura: as mudanças de estado
 * passam sempre pela máquina de estados (BikeLifecycleService).
 */
@Repository
public class BikeOverviewRepository {

    private static final String SELECT = """
            SELECT bike_id, state, state_changed_at, battery_level, speed_kmh, latitude, longitude,
                   zone_code, zone_name, position_at, open_tickets
              FROM v_bike_overview
            """;

    private static final RowMapper<BikeSummary> ROW = BikeOverviewRepository::toSummary;

    private final NamedParameterJdbcTemplate jdbc;

    public BikeOverviewRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Todas as bicicletas, por ID. {@code state} e {@code zoneCode} filtram quando não são null. */
    public List<BikeSummary> findAll(BikeState state, String zoneCode) {
        StringBuilder sql = new StringBuilder(SELECT).append(" WHERE true");
        MapSqlParameterSource params = new MapSqlParameterSource();
        if (state != null) {
            sql.append(" AND state = :state");
            params.addValue("state", state.name());
        }
        if (zoneCode != null) {
            sql.append(" AND zone_code = :zone");
            params.addValue("zone", zoneCode);
        }
        sql.append(" ORDER BY bike_id");
        return jdbc.query(sql.toString(), params, ROW);
    }

    private static BikeSummary toSummary(ResultSet rs, int row) throws SQLException {
        return new BikeSummary(
                rs.getString("bike_id"),
                BikeState.valueOf(rs.getString("state")),
                instant(rs, "state_changed_at"),
                nullableInt(rs, "battery_level"),
                nullableDouble(rs, "speed_kmh"),
                nullableDouble(rs, "latitude"),
                nullableDouble(rs, "longitude"),
                rs.getString("zone_code"),
                rs.getString("zone_name"),
                instant(rs, "position_at"),
                rs.getLong("open_tickets"));
    }

    // getObject(coluna, Double.class) falha com colunas REAL (speed_kmh) no driver do PostgreSQL:
    // lê-se como número e usa-se wasNull() para distinguir o null.
    private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static Double nullableDouble(ResultSet rs, String column) throws SQLException {
        double value = rs.getDouble(column);
        return rs.wasNull() ? null : value;
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
