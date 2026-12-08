package pt.ua.kinetiq.fleet.registration;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.Optional;

/**
 * Dados de registo da tabela bikes (colunas da V3). O estado continua a ser mudado só pelo
 * BikeLifecycleService (JPA); aqui só se insere a bicicleta nova e se editam os dados de registo.
 */
@Repository
public class BikeRegistrationRepository {

    private static final RowMapper<BikeRegistration> ROW = (rs, row) -> new BikeRegistration(
            rs.getString("bike_id"),
            rs.getString("serial_number"),
            rs.getString("imei"),
            rs.getString("model"),
            rs.getString("home_hub"),
            BikeState.valueOf(rs.getString("state")),
            instant(rs.getTimestamp("state_changed_at")),
            instant(rs.getTimestamp("registered_at")),
            rs.getString("registered_by"));

    private final NamedParameterJdbcTemplate jdbc;

    public BikeRegistrationRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<BikeRegistration> findById(String bikeId) {
        return jdbc.query("""
                        SELECT b.bike_id, b.serial_number, b.imei, b.model, z.code AS home_hub,
                               b.state, b.state_changed_at, b.registered_at, b.registered_by
                          FROM bikes b
                          LEFT JOIN zones z ON z.zone_id = b.home_zone_id
                         WHERE b.bike_id = :bikeId
                        """, new MapSqlParameterSource("bikeId", bikeId), ROW)
                .stream().findFirst();
    }

    public boolean exists(String bikeId) {
        return count("SELECT count(*) FROM bikes WHERE bike_id = :v", bikeId) > 0;
    }

    public boolean serialNumberTaken(String serialNumber) {
        return count("SELECT count(*) FROM bikes WHERE serial_number = :v", serialNumber) > 0;
    }

    /** O IMEI já está noutra bicicleta (que não {@code exceptBikeId}). */
    public boolean imeiTaken(String imei, String exceptBikeId) {
        Long n = jdbc.queryForObject("SELECT count(*) FROM bikes WHERE imei = :imei AND bike_id <> :bikeId",
                new MapSqlParameterSource("imei", imei).addValue("bikeId", exceptBikeId), Long.class);
        return n != null && n > 0;
    }

    /** zone_id de um hub; vazio se o código não existe ou não é um HUB. */
    public Optional<Integer> hubId(String zoneCode) {
        return jdbc.queryForList("SELECT zone_id FROM zones WHERE code = :code AND kind = 'HUB'",
                new MapSqlParameterSource("code", zoneCode), Integer.class).stream().findFirst();
    }

    /** Bicicleta nova: entra sempre como AVAILABLE. */
    public void insert(String bikeId, String serialNumber, String imei, String model, Integer homeZoneId,
                       String registeredBy, Instant at) {
        jdbc.update("""
                INSERT INTO bikes (bike_id, state, state_changed_at, serial_number, imei, model,
                                   home_zone_id, registered_at, registered_by)
                VALUES (:bikeId, 'AVAILABLE', :at, :serial, :imei, :model, :hub, :at, :by)
                """, new MapSqlParameterSource("bikeId", bikeId)
                .addValue("at", Timestamp.from(at))
                .addValue("serial", serialNumber)
                .addValue("imei", imei, Types.VARCHAR)
                .addValue("model", model, Types.VARCHAR)
                .addValue("hub", homeZoneId, Types.INTEGER)
                .addValue("by", registeredBy));
    }

    /**
     * Muda só os campos não nulos. Sobe a {@code version}, para um pedido de mudança de estado
     * que tenha lido a bicicleta antes dar conflito em vez de gravar por cima.
     */
    public int update(String bikeId, String imei, String model, Integer homeZoneId) {
        return jdbc.update("""
                UPDATE bikes
                   SET imei         = COALESCE(:imei, imei),
                       model        = COALESCE(:model, model),
                       home_zone_id = COALESCE(:hub, home_zone_id),
                       version      = version + 1
                 WHERE bike_id = :bikeId
                """, new MapSqlParameterSource("bikeId", bikeId)
                .addValue("imei", imei, Types.VARCHAR)
                .addValue("model", model, Types.VARCHAR)
                .addValue("hub", homeZoneId, Types.INTEGER));
    }

    private long count(String sql, String value) {
        Long n = jdbc.queryForObject(sql, new MapSqlParameterSource("v", value), Long.class);
        return n == null ? 0 : n;
    }

    private static Instant instant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
