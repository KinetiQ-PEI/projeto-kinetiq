package pt.ua.kinetiq.fleet.alerts;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Lê telemetry.device.processed, aplica as {@link AlertRules} e publica os alertas em fleet.alerts.
 * A cada {@code kinetiq.alerts.connection-check-interval} procura bicicletas sem sinal.
 *
 * <p>Grupo próprio, a começar no fim do tópico: no primeiro arranque não reavalia a telemetria antiga
 * (até 7 dias), o que geraria alertas de situações que já passaram. Isso não chega quando há atraso
 * (serviço em baixo, ou o Telemetry Processing a recuperar o que ficou para trás): essas leituras antigas
 * são ignoradas aqui, antes de procurar a zona (ver {@link AlertRules}).
 */
@Component
public class TelemetryAlertsListener {

    private static final Logger log = LoggerFactory.getLogger(TelemetryAlertsListener.class);

    private final ObjectMapper objectMapper;
    private final ZoneLocator zones;
    private final AlertRules rules;
    private final AlertPublisher publisher;

    public TelemetryAlertsListener(ObjectMapper objectMapper, ZoneLocator zones, AlertRules rules,
                                   AlertPublisher publisher) {
        this.objectMapper = objectMapper;
        this.zones = zones;
        this.rules = rules;
        this.publisher = publisher;
    }

    @KafkaListener(id = "alert-rules", groupId = "fleet-management-alert-rules",
            topics = "${kinetiq.topics.telemetry-processed}", properties = "auto.offset.reset=latest")
    public void onTelemetry(String message) {
        Optional<TelemetryReading> reading;
        try {
            reading = TelemetryReading.from(objectMapper.readTree(message));
        } catch (JsonProcessingException e) {
            reading = Optional.empty();
        }
        if (reading.isEmpty()) {
            log.warn("Ignoring telemetry message without the fields the alert rules need: {}", message);
            return;
        }
        TelemetryReading r = reading.get();
        if (!rules.isCurrent(r)) {
            log.debug("Ignoring old telemetry for bike {} ({} ms)", r.bikeId(), r.timestamp());
            return;
        }
        ZoneLocator.ZoneMatch zone = zones.zoneAt(r.latitude(), r.longitude()).orElse(null);
        rules.onTelemetry(r, zone).forEach(publisher::publish);
    }

    @Scheduled(fixedDelayString = "${kinetiq.alerts.connection-check-interval:PT15S}")
    public void checkConnections() {
        rules.checkConnections().forEach(publisher::publish);
    }
}
