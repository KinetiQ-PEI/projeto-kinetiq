package pt.ua.kinetiq.fleet.alerts;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumidor de fleet.alerts: grava cada alerta (das regras ou do ML) com o {@link AlertStore}.
 * Substitui o JDBC Sink, que não escreve mensagens JSON sem schema (docs/data-model.md, secção 4).
 *
 * <p>Mensagens inválidas, ou de bicicletas/zonas que não existem na base de dados, são registadas no
 * log e ignoradas: voltar a tentar não as corrigia. Outros erros (ex.: base de dados em baixo) seguem
 * para o error handler do Spring Kafka, que volta a tentar.
 */
@Component
public class FleetAlertsListener {

    private static final Logger log = LoggerFactory.getLogger(FleetAlertsListener.class);

    private final ObjectMapper objectMapper;
    private final AlertStore store;

    public FleetAlertsListener(ObjectMapper objectMapper, AlertStore store) {
        this.objectMapper = objectMapper;
        this.store = store;
    }

    @KafkaListener(id = "alerts-store", groupId = "fleet-management-alerts-store",
            topics = "${kinetiq.topics.fleet-alerts}")
    public void onAlert(String message) {
        AlertEvent alert;
        try {
            alert = objectMapper.readValue(message, AlertEvent.class);
        } catch (JsonProcessingException e) {
            log.warn("Ignoring alert that is not valid JSON: {}", message);
            return;
        }
        if (!isComplete(alert)) {
            log.warn("Ignoring alert with missing fields: {}", message);
            return;
        }
        try {
            if (!store.save(alert, message)) {
                log.debug("Alert {} was already stored", alert.alertId());
            }
        } catch (DataIntegrityViolationException e) {
            log.warn("Ignoring alert {} rejected by the database (unknown bike or zone?): {}",
                    alert.alertId(), e.getMostSpecificCause().getMessage());
        }
    }

    /** Os campos obrigatórios do alert-schema.json (o UNAUTHORIZED_ZONE também exige zona). */
    private static boolean isComplete(AlertEvent a) {
        return a.alertId() != null && a.bikeId() != null && a.timestamp() > 0
                && a.alertType() != null && a.severity() != null
                && (!AlertEvent.UNAUTHORIZED_ZONE.equals(a.alertType()) || a.zoneId() != null);
    }
}
