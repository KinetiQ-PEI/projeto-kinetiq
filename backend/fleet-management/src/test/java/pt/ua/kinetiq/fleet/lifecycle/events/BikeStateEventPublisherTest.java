package pt.ua.kinetiq.fleet.lifecycle.events;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BikeStateEventPublisherTest {
    @Test
    @SuppressWarnings("unchecked")
    void countsAsynchronousPostCommitPublicationFailure() {
        KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);
        SimpleMeterRegistry metrics = new SimpleMeterRegistry();
        BikeStateChangedEvent event = new BikeStateChangedEvent("1.0", "event-1", "bike-1", 1,
                null, null, null, null, null, null);
        CompletableFuture<SendResult<String, Object>> failed = new CompletableFuture<>();
        failed.completeExceptionally(new IllegalStateException("Kafka unavailable"));
        when(kafka.send(eq("fleet.events.status"), eq("bike-1"), any())).thenReturn(failed);

        new BikeStateEventPublisher(kafka, "fleet.events.status", metrics).onStateChanged(event);

        assertThat(metrics.counter("kinetiq.fleet.event.publish.failures").count()).isEqualTo(1);
    }
}
