package pt.ua.kinetiq.fleet.maintenance;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Leitura da tabela alerts (gravada pelo consumidor de fleet.alerts, KIQ-68) e acknowledge. */
@Repository
public class AlertRepository {

    // handling: TICKET_OPEN se há ticket por resolver com este alerta; senão ACKNOWLEDGED ou OPEN.
    private static final String SELECT = """
            SELECT a.alert_id, a.bike_id, a.occurred_at, a.alert_type, a.severity, a.zone_code, a.details,
                   CASE
                     WHEN EXISTS (SELECT 1 FROM maintenance_tickets t
                                   WHERE t.alert_id = a.alert_id AND t.status <> 'RESOLVED') THEN 'TICKET_OPEN'
                     WHEN a.acknowledged_at IS NOT NULL THEN 'ACKNOWLEDGED'
                     ELSE 'OPEN'
                   END AS handling
              FROM alerts a
            """;

    private static final RowMapper<FleetAlert> ROW = AlertRepository::toAlert;

    private final NamedParameterJdbcTemplate jdbc;

    public AlertRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Alertas em aberto: todos os que ainda não têm um ticket resolvido. Os mais recentes primeiro,
     * no máximo 200 (o Overview só mostra os primeiros).
     */
    public List<FleetAlert> findOpen() {
        return jdbc.query(SELECT + """
                 WHERE NOT EXISTS (SELECT 1 FROM maintenance_tickets t
                                    WHERE t.alert_id = a.alert_id AND t.status = 'RESOLVED')
                 ORDER BY a.occurred_at DESC
                 LIMIT 200
                """, ROW);
    }

    public Optional<FleetAlert> findById(UUID alertId) {
        return jdbc.query(SELECT + " WHERE a.alert_id = :id", new MapSqlParameterSource("id", alertId), ROW)
                .stream().findFirst();
    }

    /** Marca o alerta como visto (só a primeira vez conta). Devolve 0 se o alerta não existe. */
    public int acknowledge(UUID alertId, Instant at) {
        return jdbc.update("""
                UPDATE alerts SET acknowledged_at = coalesce(acknowledged_at, :at) WHERE alert_id = :id
                """, new MapSqlParameterSource()
                .addValue("id", alertId)
                .addValue("at", Timestamp.from(at)));
    }

    private static FleetAlert toAlert(ResultSet rs, int row) throws SQLException {
        Instant occurredAt = MaintenanceTicketRepository.instant(rs, "occurred_at");
        return new FleetAlert(
                "1.0",
                rs.getObject("alert_id", UUID.class),
                rs.getString("bike_id"),
                occurredAt.toEpochMilli(),
                rs.getString("alert_type"),
                rs.getString("severity"),
                rs.getString("zone_code"),
                rs.getString("details"),
                rs.getString("handling"));
    }
}
