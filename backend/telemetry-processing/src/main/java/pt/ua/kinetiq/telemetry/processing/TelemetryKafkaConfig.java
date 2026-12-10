package pt.ua.kinetiq.telemetry.processing;

import io.micrometer.core.instrument.MeterRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer.HeaderNames.HeadersToAdd;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;
import pt.ua.kinetiq.telemetry.validation.TelemetryValidator;

import java.nio.charset.StandardCharsets;

/**
 * Para onde vão as mensagens que falham:
 * <ul>
 *   <li>rejeitadas pela validação → telemetry.device.dlq, logo à primeira, com o motivo nos headers;</li>
 *   <li>outros erros (ex.: o Kafka não confirmou o envio para o processed) → repete com espera crescente
 *       (1 s, 2 s, 4 s, ... até 30 s) até conseguir. Não vão para a DLQ: a mensagem não tem nada de errado.</li>
 * </ul>
 */
@Configuration
public class TelemetryKafkaConfig {

    /** Tipo de erro: INVALID_JSON, SCHEMA_VIOLATION ou BIKE_ID_MISMATCH. */
    public static final String REJECTION_REASON_HEADER = "x-rejection-reason";
    /** Explicação, ex.: {@code $.metrics.batteryLevel: must have a maximum value of 100}. */
    public static final String REJECTION_DETAIL_HEADER = "x-rejection-detail";

    private static final long RETRY_INITIAL_INTERVAL_MS = 1_000;
    private static final long RETRY_MAX_INTERVAL_MS = 30_000;

    @Bean
    TelemetryValidator telemetryValidator(ObjectMapper objectMapper,
                                          @Value("${kinetiq.telemetry.bike-key-prefix}") String bikeKeyPrefix) {
        return new TelemetryValidator(objectMapper, bikeKeyPrefix);
    }

    /** O Spring Boot liga este error handler ao listener automaticamente. */
    @Bean
    DefaultErrorHandler errorHandler(KafkaTemplate<String, byte[]> kafkaTemplate,
                                     @Value("${kinetiq.topics.telemetry-dlq}") String dlqTopic,
                                     MeterRegistry metrics) {
        // Mesma partição de onde veio (a DLQ tem as mesmas partições do raw); a chave e o payload ficam iguais.
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, exception) -> new TopicPartition(dlqTopic, record.partition()));
        recoverer.setHeadersFunction((record, exception) -> rejectionHeaders(exception));
        // Uma rejeição não é um bug: o stack trace só enchia a DLQ
        recoverer.excludeHeader(HeadersToAdd.EX_STACKTRACE);
        recoverer.setFailIfSendResultIsError(true);

        ExponentialBackOff backOff = new ExponentialBackOff(RETRY_INITIAL_INTERVAL_MS, 2);
        backOff.setMaxInterval(RETRY_MAX_INTERVAL_MS);

        DefaultErrorHandler errorHandler = new DefaultErrorHandler((record, exception) -> {
            recoverer.accept(record, exception);
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof TelemetryRejectedException rejected) {
                    metrics.counter("kinetiq.telemetry.dlq", "reason", rejected.reason().name()).increment();
                    break;
                }
            }
        }, backOff);
        errorHandler.addNotRetryableExceptions(TelemetryRejectedException.class);
        return errorHandler;
    }

    /** Headers do motivo, se o erro foi uma rejeição (vem embrulhado numa exceção do Spring Kafka). */
    private static Headers rejectionHeaders(Exception exception) {
        RecordHeaders headers = new RecordHeaders();
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof TelemetryRejectedException rejected) {
                headers.add(REJECTION_REASON_HEADER, rejected.reason().name().getBytes(StandardCharsets.UTF_8));
                headers.add(REJECTION_DETAIL_HEADER, rejected.detail().getBytes(StandardCharsets.UTF_8));
                break;
            }
        }
        return headers;
    }
}
