package pt.ua.kinetiq.fleet.maintenance;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Acesso à tabela maintenance_tickets (V2__fleet_data_model.sql). */
@Repository
public class MaintenanceTicketRepository {

    private static final String SELECT = """
            SELECT ticket_id, code, bike_id, alert_id, source, severity, title, details, status,
                   assigned_to, resolution, resolution_notes, opened_at, claimed_at, resolved_at
              FROM maintenance_tickets
            """;

    private static final RowMapper<MaintenanceTicket> ROW = MaintenanceTicketRepository::toTicket;

    private final NamedParameterJdbcTemplate jdbc;

    public MaintenanceTicketRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Cria um ticket OPEN; o código (T-0001, ...) é gerado pela base de dados. */
    public UUID insert(String bikeId, UUID alertId, TicketSource source, String severity, String title,
                       String details, Instant openedAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO maintenance_tickets (ticket_id, bike_id, alert_id, source, severity, title, details, opened_at)
                VALUES (:id, :bikeId, :alertId, :source, :severity, :title, :details, :openedAt)
                """, new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("bikeId", bikeId)
                .addValue("alertId", alertId)
                .addValue("source", source.name())
                .addValue("severity", severity)
                .addValue("title", title)
                .addValue("details", details)
                .addValue("openedAt", Timestamp.from(openedAt)));
        return id;
    }

    public Optional<MaintenanceTicket> findById(UUID ticketId) {
        return jdbc.query(SELECT + " WHERE ticket_id = :id", new MapSqlParameterSource("id", ticketId), ROW)
                .stream().findFirst();
    }

    /** Tickets, dos mais recentes para os mais antigos; {@code status} filtra quando não é null. */
    public List<MaintenanceTicket> findAll(TicketStatus status) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = "";
        if (status != null) {
            where = " WHERE status = :status";
            params.addValue("status", status.name());
        }
        return jdbc.query(SELECT + where + " ORDER BY opened_at DESC", params, ROW);
    }

    /** Há algum ticket por resolver (OPEN ou CLAIMED) desta bicicleta? */
    public boolean hasUnresolvedForBike(String bikeId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM maintenance_tickets WHERE bike_id = :bikeId AND status <> 'RESOLVED')",
                new MapSqlParameterSource("bikeId", bikeId), Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    /** Há algum ticket por resolver aberto a partir deste alerta? */
    public boolean hasUnresolvedForAlert(UUID alertId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM maintenance_tickets WHERE alert_id = :alertId AND status <> 'RESOLVED')",
                new MapSqlParameterSource("alertId", alertId), Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    /** OPEN → CLAIMED. Devolve 0 se o ticket não estava OPEN. */
    public int claim(UUID ticketId, String technicianId, Instant at) {
        return jdbc.update("""
                UPDATE maintenance_tickets
                   SET status = 'CLAIMED', assigned_to = :tech, claimed_at = :at
                 WHERE ticket_id = :id AND status = 'OPEN'
                """, new MapSqlParameterSource()
                .addValue("id", ticketId)
                .addValue("tech", technicianId)
                .addValue("at", Timestamp.from(at)));
    }

    /** CLAIMED → RESOLVED. Devolve 0 se o ticket não estava CLAIMED. */
    public int resolve(UUID ticketId, TicketResolution resolution, String notes, Instant at) {
        return jdbc.update("""
                UPDATE maintenance_tickets
                   SET status = 'RESOLVED', resolution = :resolution, resolution_notes = :notes, resolved_at = :at
                 WHERE ticket_id = :id AND status = 'CLAIMED'
                """, new MapSqlParameterSource()
                .addValue("id", ticketId)
                .addValue("resolution", resolution.name())
                .addValue("notes", notes)
                .addValue("at", Timestamp.from(at)));
    }

    private static MaintenanceTicket toTicket(ResultSet rs, int row) throws SQLException {
        String resolution = rs.getString("resolution");
        return new MaintenanceTicket(
                rs.getObject("ticket_id", UUID.class),
                rs.getString("code"),
                rs.getString("bike_id"),
                rs.getObject("alert_id", UUID.class),
                TicketSource.valueOf(rs.getString("source")),
                rs.getString("severity"),
                rs.getString("title"),
                rs.getString("details"),
                TicketStatus.valueOf(rs.getString("status")),
                rs.getString("assigned_to"),
                null,
                resolution == null ? null : TicketResolution.valueOf(resolution),
                rs.getString("resolution_notes"),
                instant(rs, "opened_at"),
                instant(rs, "claimed_at"),
                instant(rs, "resolved_at"));
    }

    static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
