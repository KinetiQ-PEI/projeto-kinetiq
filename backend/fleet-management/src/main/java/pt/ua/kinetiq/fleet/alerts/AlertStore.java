package pt.ua.kinetiq.fleet.alerts;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;

/**
 * Grava os alertas de fleet.alerts na tabela alerts e uma cópia em fleet_events (event store).
 * O alertId é a chave nas duas tabelas: um reenvio do mesmo alerta não cria linhas novas.
 */
@Repository
public class AlertStore {

    static final String TOPIC = "fleet.alerts";

    private final NamedParameterJdbcTemplate jdbc;

    public AlertStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Grava o alerta e a cópia na mesma transação.
     *
     * @param payload a mensagem tal como chegou do Kafka (vai para fleet_events.payload)
     * @return true se o alerta é novo, false se já estava gravado
     * @throws org.springframework.dao.DataIntegrityViolationException se a bicicleta ou a zona não existem
     */
    @Transactional
    public boolean save(AlertEvent alert, String payload) {
        Timestamp occurredAt = Timestamp.from(Instant.ofEpochMilli(alert.timestamp()));

        jdbc.update("""
                INSERT INTO fleet_events (event_id, topic, event_type, bike_id, occurred_at, payload)
                VALUES (:id, :topic, :type, :bikeId, :occurredAt, CAST(:payload AS jsonb))
                ON CONFLICT (event_id) DO NOTHING
                """, new MapSqlParameterSource()
                .addValue("id", alert.alertId())
                .addValue("topic", TOPIC)
                .addValue("type", alert.alertType())
                .addValue("bikeId", alert.bikeId())
                .addValue("occurredAt", occurredAt)
                .addValue("payload", payload));

        int inserted = jdbc.update("""
                INSERT INTO alerts (alert_id, bike_id, alert_type, severity, zone_code, details, occurred_at)
                VALUES (:id, :bikeId, :type, :severity, :zone, :details, :occurredAt)
                ON CONFLICT (alert_id) DO NOTHING
                """, new MapSqlParameterSource()
                .addValue("id", alert.alertId())
                .addValue("bikeId", alert.bikeId())
                .addValue("type", alert.alertType())
                .addValue("severity", alert.severity())
                .addValue("zone", alert.zoneId(), Types.VARCHAR)
                .addValue("details", alert.details(), Types.VARCHAR)
                .addValue("occurredAt", occurredAt));
        return inserted == 1;
    }
}
