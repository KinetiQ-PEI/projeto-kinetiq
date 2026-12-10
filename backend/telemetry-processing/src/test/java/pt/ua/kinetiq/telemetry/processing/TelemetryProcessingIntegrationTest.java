package pt.ua.kinetiq.telemetry.processing;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * O caminho completo com um Kafka embebido (não precisa de Docker): raw → processed ou DLQ.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        // Em produção começa nas mensagens novas; aqui lê desde o início para não perder as do teste
        "spring.kafka.consumer.auto-offset-reset=earliest"
})
@AutoConfigureObservability
@EmbeddedKafka(partitions = 3,
        topics = {TelemetryProcessingIntegrationTest.RAW, TelemetryProcessingIntegrationTest.PROCESSED,
                TelemetryProcessingIntegrationTest.DLQ})
class TelemetryProcessingIntegrationTest {

    static final String RAW = "telemetry.device.raw";
    static final String PROCESSED = "telemetry.device.processed";
    static final String DLQ = "telemetry.device.dlq";
    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    @Autowired
    private EmbeddedKafkaBroker broker;
    @Autowired
    private KafkaTemplate<String, byte[]> kafkaTemplate;
    @Autowired
    private TestRestTemplate rest;

    private Consumer<String, byte[]> consumer;
    /** Tudo o que o consumidor de teste já leu do processed e da DLQ. */
    private final List<ConsumerRecord<String, byte[]>> seen = new ArrayList<>();

    @Test
    void healthEndpointIsAvailableOverHttp() {
        var response = rest.getForEntity("/actuator/health", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("\"status\":\"UP\"");
        assertThat(rest.getForEntity("/actuator/health/liveness", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(rest.getForEntity("/actuator/health/readiness", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void prometheusEndpointExportsMetrics() {
        var response = rest.getForEntity("/actuator/prometheus", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("jvm_memory_used_bytes");
    }

    @BeforeEach
    void subscribe() {
        Map<String, Object> props = KafkaTestUtils.consumerProps("test-" + UUID.randomUUID(), "false", broker);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        consumer = new DefaultKafkaConsumerFactory<>(props, new StringDeserializer(), new ByteArrayDeserializer())
                .createConsumer();
        consumer.subscribe(List.of(PROCESSED, DLQ));
    }

    @AfterEach
    void close() {
        consumer.close();
    }

    /** Um bikeId diferente em cada teste, para os testes não verem as mensagens uns dos outros. */
    private static final AtomicInteger NEXT_BIKE = new AtomicInteger(1);

    private static String newBikeId() {
        return String.format("MB-2026-%03d", NEXT_BIKE.getAndIncrement());
    }

    private static String event(String bikeId, int batteryLevel) {
        return """
                {"schemaVersion":"1.0","eventId":"%s","bikeId":"%s","timestamp":%d,
                 "location":{"latitude":40.6405,"longitude":-8.6538},
                 "metrics":{"speed":18.5,"batteryLevel":%d},"status":"IN_USE"}"""
                .formatted(UUID.randomUUID(), bikeId, Instant.now().toEpochMilli(), batteryLevel);
    }

    private void sendRaw(Integer partition, String key, String value) throws Exception {
        kafkaTemplate.send(new ProducerRecord<>(RAW, partition, key, value.getBytes(StandardCharsets.UTF_8))).get();
    }

    /** Espera por uma mensagem com esta chave neste tópico. */
    private ConsumerRecord<String, byte[]> await(String topic, String key) {
        Instant deadline = Instant.now().plus(TIMEOUT);
        while (Instant.now().isBefore(deadline)) {
            for (ConsumerRecord<String, byte[]> r : seen) {
                if (r.topic().equals(topic) && key.equals(r.key())) {
                    return r;
                }
            }
            consumer.poll(Duration.ofMillis(200)).forEach(seen::add);
        }
        return fail("No message with key %s in %s after %s", key, topic, TIMEOUT);
    }

    private static String header(ConsumerRecord<?, ?> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }

    @Test
    void aValidMessageGoesToProcessedKeyedByBikeId() throws Exception {
        String bikeId = newBikeId();
        String payload = event(bikeId, 77);

        sendRaw(null, "kinetiq/bikes/" + bikeId + "/telemetry", payload);

        ConsumerRecord<String, byte[]> processed = await(PROCESSED, bikeId);
        assertThat(new String(processed.value(), StandardCharsets.UTF_8)).isEqualTo(payload);
        assertThat(seen).noneMatch(r -> r.topic().equals(DLQ) && r.key().contains(bikeId));
    }

    @Test
    void anInvalidMessageGoesToTheDlqWithTheReason() throws Exception {
        String bikeId = newBikeId();
        String key = "kinetiq/bikes/" + bikeId + "/telemetry";
        String payload = event(bikeId, 150);

        sendRaw(2, key, payload);

        ConsumerRecord<String, byte[]> rejected = await(DLQ, key);
        // Igual ao original: mesma chave, mesmo payload e mesma partição
        assertThat(new String(rejected.value(), StandardCharsets.UTF_8)).isEqualTo(payload);
        assertThat(rejected.partition()).isEqualTo(2);
        assertThat(header(rejected, TelemetryKafkaConfig.REJECTION_REASON_HEADER)).isEqualTo("SCHEMA_VIOLATION");
        assertThat(header(rejected, TelemetryKafkaConfig.REJECTION_DETAIL_HEADER))
                .isEqualTo("$.metrics.batteryLevel: must have a maximum value of 100");
        // De onde veio (headers do Spring Kafka), sem o stack trace
        assertThat(header(rejected, "kafka_dlt-original-topic")).isEqualTo(RAW);
        assertThat(header(rejected, "kafka_dlt-exception-stacktrace")).isNull();
    }

    @Test
    void heartboxMessagesAreIgnored() throws Exception {
        String bikeId = newBikeId();
        String bikeKey = "kinetiq/bikes/" + bikeId + "/telemetry";

        // Na mesma partição: quando a mensagem da bicicleta chegar à DLQ, a da HeartBox já foi processada
        sendRaw(0, "heartbox/heart/bpm", "72");
        sendRaw(0, bikeKey, "isto não é JSON");

        ConsumerRecord<String, byte[]> rejected = await(DLQ, bikeKey);
        assertThat(header(rejected, TelemetryKafkaConfig.REJECTION_REASON_HEADER)).isEqualTo("INVALID_JSON");
        assertThat(seen).noneMatch(r -> "heartbox/heart/bpm".equals(r.key()));
    }
}
