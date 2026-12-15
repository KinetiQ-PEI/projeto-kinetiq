package pt.ua.kinetiq.fleet.telemetry;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.kafka.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * O que fazer quando gravar uma posição falha. Só para o {@link BikePositionListener}: os outros
 * listeners do serviço continuam com o comportamento por omissão do Spring.
 */
@Configuration
public class BikePositionKafkaConfig {

    private static final Logger log = LoggerFactory.getLogger(BikePositionKafkaConfig.class);
    static final String CONTAINER_FACTORY = "bikePositionsContainerFactory";

    @Bean(CONTAINER_FACTORY)
    ConcurrentKafkaListenerContainerFactory<Object, Object> bikePositionsContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
            ConsumerFactory<Object, Object> consumerFactory,
            MeterRegistry metrics) {
        ConcurrentKafkaListenerContainerFactory<Object, Object> factory = new ConcurrentKafkaListenerContainerFactory<>();
        configurer.configure(factory, consumerFactory);
        factory.setCommonErrorHandler(bikePositionsErrorHandler(metrics));
        return factory;
    }

    /**
     * Base de dados em baixo: repete a mesma mensagem com espera crescente (1 s, 2 s, 4 s... até 30 s)
     * até voltar, sem perder nada; entretanto a partição fica parada.
     *
     * <p>Exceção: se a base de dados recusar os valores (violação de uma CHECK), repetir não ajuda. A
     * mensagem é saltada e fica no log. Não deve acontecer, porque o telemetry-processing valida os
     * mesmos limites.
     */
    static DefaultErrorHandler bikePositionsErrorHandler(MeterRegistry metrics) {
        ExponentialBackOff backOff = new ExponentialBackOff(1_000, 2);
        backOff.setMaxInterval(30_000);
        DefaultErrorHandler handler = new DefaultErrorHandler((record, error) -> {
            metrics.counter("kinetiq.fleet.position.discarded", "reason", "data_integrity").increment();
            log.error("Discarding position record after Kafka listener failure: topic={} partition={} offset={}",
                    record.topic(), record.partition(), record.offset(), error);
        }, backOff);
        handler.addNotRetryableExceptions(DataIntegrityViolationException.class);
        return handler;
    }
}
