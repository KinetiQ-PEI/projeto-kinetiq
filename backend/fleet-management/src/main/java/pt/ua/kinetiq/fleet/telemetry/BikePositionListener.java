package pt.ua.kinetiq.fleet.telemetry;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lê telemetry.device.processed e grava a última posição de cada bicicleta em bike_positions.
 *
 * <p>Grupo próprio, a começar no início do tópico (earliest): no primeiro arranque apanha a última
 * posição de cada bicicleta do histórico; as mensagens antigas não estragam nada, porque o
 * {@link BikePositionRepository} ignora as que são mais antigas do que a gravada.
 *
 * <p>Se a base de dados falhar, a exceção sobe e o {@link BikePositionKafkaConfig} repete até voltar.
 */
@Component
public class BikePositionListener {

    private static final Logger log = LoggerFactory.getLogger(BikePositionListener.class);

    private final ObjectMapper objectMapper;
    private final BikePositionRepository positions;
    private final MeterRegistry metrics;
    // Bicicletas não registadas já avisadas: um aviso por bicicleta, não um a cada mensagem
    private final Set<String> warnedUnknownBikes = ConcurrentHashMap.newKeySet();

    public BikePositionListener(ObjectMapper objectMapper, BikePositionRepository positions,
                                MeterRegistry metrics) {
        this.objectMapper = objectMapper;
        this.positions = positions;
        this.metrics = metrics;
    }

    @KafkaListener(id = "bike-positions", groupId = "fleet-management-bike-positions",
            topics = "${kinetiq.topics.telemetry-processed}",
            containerFactory = BikePositionKafkaConfig.CONTAINER_FACTORY)
    public void onTelemetry(String message) {
        Optional<BikePosition> position = parse(message);
        if (position.isEmpty()) {
            // O telemetry-processing já valida tudo: isto só acontece se alguém escrever no tópico à mão
            log.warn("Ignoring telemetry message without the fields bike_positions needs: {}", message);
            metrics.counter("kinetiq.fleet.position.discarded", "reason", "invalid_payload").increment();
            return;
        }
        BikePosition p = position.get();
        switch (positions.save(p)) {
            case SAVED -> { }
            case STALE -> {
                metrics.counter("kinetiq.fleet.position.stale").increment();
                log.debug("Ignoring telemetry of {} at {}: a newer one is already saved",
                        p.bikeId(), p.recordedAt());
            }
            case UNKNOWN_BIKE -> {
                metrics.counter("kinetiq.fleet.position.discarded", "reason", "unknown_bike").increment();
                if (warnedUnknownBikes.add(p.bikeId())) {
                    log.warn("Ignoring telemetry of {}: bike is not registered (POST /bikes). "
                            + "Further messages of this bike are ignored without a warning.", p.bikeId());
                }
            }
        }
    }

    /** Os campos de docs/schemas/telemetry-schema.json que vão para bike_positions; vazio se faltar algum. */
    private Optional<BikePosition> parse(String message) {
        JsonNode event;
        try {
            event = objectMapper.readTree(message);
        } catch (JsonProcessingException e) {
            return Optional.empty();
        }
        JsonNode bikeId = event.path("bikeId");
        JsonNode timestamp = event.path("timestamp");
        JsonNode latitude = event.path("location").path("latitude");
        JsonNode longitude = event.path("location").path("longitude");
        JsonNode speed = event.path("metrics").path("speed");
        JsonNode battery = event.path("metrics").path("batteryLevel");
        JsonNode odometer = event.path("metrics").path("odometer");
        if (!bikeId.isTextual() || !timestamp.isIntegralNumber() || !latitude.isNumber()
                || !longitude.isNumber() || !speed.isNumber() || !battery.isIntegralNumber()) {
            return Optional.empty();
        }
        return Optional.of(new BikePosition(bikeId.asText(), latitude.asDouble(), longitude.asDouble(),
                speed.asDouble(), battery.asInt(), odometer.isNumber() ? odometer.asDouble() : null,
                Instant.ofEpochMilli(timestamp.asLong())));
    }
}
