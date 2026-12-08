package pt.ua.kinetiq.fleet.alerts;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Publica alertas no tópico fleet.alerts, com chave = bikeId (alertas da mesma bicicleta por ordem). */
@Component
public class AlertPublisher {

    private static final Logger log = LoggerFactory.getLogger(AlertPublisher.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final String topic;

    public AlertPublisher(KafkaTemplate<String, Object> kafkaTemplate,
                          @Value("${kinetiq.topics.fleet-alerts}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    public void publish(AlertEvent alert) {
        log.info("Alert {} {} for bike {}", alert.alertType(), alert.severity(), alert.bikeId());
        kafkaTemplate.send(topic, alert.bikeId(), alert).whenComplete((result, error) -> {
            if (error != null) {
                log.error("Could not publish alert {} for bike {}", alert.alertId(), alert.bikeId(), error);
            }
        });
    }
}
