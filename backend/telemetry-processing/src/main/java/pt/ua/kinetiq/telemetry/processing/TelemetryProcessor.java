package pt.ua.kinetiq.telemetry.processing;

import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import pt.ua.kinetiq.telemetry.validation.TelemetryValidator;
import pt.ua.kinetiq.telemetry.validation.ValidationResult.Rejected;
import pt.ua.kinetiq.telemetry.validation.ValidationResult.Valid;

import java.util.concurrent.ExecutionException;

/**
 * Lê telemetry.device.raw e encaminha cada mensagem das bicicletas:
 * <ul>
 *   <li>válida → telemetry.device.processed, com chave = bikeId (as mensagens da mesma bicicleta ficam
 *       na mesma partição, por ordem) e o mesmo payload;</li>
 *   <li>inválida → lança {@link TelemetryRejectedException}; o error handler põe-na na DLQ com o motivo
 *       (ver {@link TelemetryKafkaConfig}).</li>
 * </ul>
 * As chaves que não começam pelo prefixo das bicicletas (ex.: heartbox/...) são ignoradas.
 */
@Component
public class TelemetryProcessor {

    private static final Logger log = LoggerFactory.getLogger(TelemetryProcessor.class);

    private final TelemetryValidator validator;
    private final KafkaTemplate<String, byte[]> kafkaTemplate;
    private final String processedTopic;
    private final String bikeKeyPrefix;
    private final MeterRegistry metrics;

    public TelemetryProcessor(TelemetryValidator validator,
                              KafkaTemplate<String, byte[]> kafkaTemplate,
                              @Value("${kinetiq.topics.telemetry-processed}") String processedTopic,
                              @Value("${kinetiq.telemetry.bike-key-prefix}") String bikeKeyPrefix,
                              MeterRegistry metrics) {
        this.validator = validator;
        this.kafkaTemplate = kafkaTemplate;
        this.processedTopic = processedTopic;
        this.bikeKeyPrefix = bikeKeyPrefix;
        this.metrics = metrics;
    }

    @KafkaListener(id = "telemetry-processing", topics = "${kinetiq.topics.telemetry-raw}")
    public void process(ConsumerRecord<String, byte[]> record) throws ExecutionException, InterruptedException {
        String key = record.key();
        if (key == null || !key.startsWith(bikeKeyPrefix)) {
            log.debug("Ignoring message that is not bike telemetry: key={}", key);
            return;
        }

        metrics.counter("kinetiq.telemetry.received").increment();

        switch (validator.validate(key, record.value())) {
            case Valid valid -> {
                    // Espera pela confirmação do Kafka: o offset do raw só avança depois de a mensagem estar
                    // gravada no processed (at-least-once). Se falhar, o error handler tenta outra vez.
                    kafkaTemplate.send(processedTopic, valid.bikeId(), record.value()).get();
                    metrics.counter("kinetiq.telemetry.processed").increment();
            }
            case Rejected rejected -> {
                log.warn("Rejected message from {} ({}): {}", key, rejected.reason(), rejected.detail());
                throw new TelemetryRejectedException(rejected.reason(), rejected.detail());
            }
        }
    }
}
