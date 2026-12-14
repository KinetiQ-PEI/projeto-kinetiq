package pt.ua.kinetiq.fleet.alerts;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Regras de alerta sobre a telemetria validada (KIQ-68):
 * <ul>
 *   <li>{@code LOW_BATTERY}: bateria &lt; 15% → WARNING; &lt; 5% → CRITICAL;</li>
 *   <li>{@code UNAUTHORIZED_ZONE}: a bicicleta entra numa zona RESTRICTED;</li>
 *   <li>{@code CONNECTION_LOST}: mais de {@code connectionTimeout} sem telemetria → INFO.</li>
 * </ul>
 * Cada alerta sai uma vez quando a condição começa e não se repete enquanto ela se mantiver: um
 * LOW_BATTERY por descida abaixo de cada limite, um UNAUTHORIZED_ZONE por entrada na zona, um
 * CONNECTION_LOST por perda de ligação.
 *
 * <p>Só contam leituras recentes (até {@code maxTelemetryAge}): depois de o Telemetry Processing ou este
 * serviço estarem em baixo, o atraso acumulado chega como mensagens novas e geraria alertas de situações que
 * já passaram. As leituras antigas são ignoradas e não mexem no estado; a primeira leitura atual volta a
 * avaliar tudo (se a bicicleta ainda estiver na zona proibida, o alerta sai nessa altura).
 *
 * <p>O estado de cada bicicleta fica em memória. Se o serviço reiniciar, uma condição que já estava
 * ativa volta a gerar um alerta na primeira telemetria; o CONNECTION_LOST só se aplica a bicicletas
 * de que já chegou telemetria desde o arranque.
 */
@Component
public class AlertRules {

    static final int LOW_BATTERY_PCT = 15;
    static final int CRITICAL_BATTERY_PCT = 5;

    /** Por ordem de gravidade: só se gera alerta quando a banda piora. */
    private enum BatteryBand { OK, LOW, CRITICAL }

    private static final class BikeState {
        Instant lastSeen;
        BatteryBand battery = BatteryBand.OK;
        String zoneCode;
        String restrictedZone;
        boolean connectionLost;
    }

    private final Clock clock;
    private final Duration connectionTimeout;
    private final Duration maxTelemetryAge;
    private final Map<String, BikeState> bikes = new HashMap<>();

    public AlertRules(Clock clock,
                      @Value("${kinetiq.alerts.connection-timeout:PT2M}") Duration connectionTimeout,
                      @Value("${kinetiq.alerts.max-telemetry-age:PT1M}") Duration maxTelemetryAge) {
        this.clock = clock;
        this.connectionTimeout = connectionTimeout;
        this.maxTelemetryAge = maxTelemetryAge;
    }

    /** True se a leitura é recente o suficiente para gerar alertas (não mais antiga que {@code maxTelemetryAge}). */
    public boolean isCurrent(TelemetryReading reading) {
        return !Instant.ofEpochMilli(reading.timestamp()).isBefore(clock.instant().minus(maxTelemetryAge));
    }

    /**
     * Avalia uma leitura de telemetria.
     *
     * @param zone a zona onde a bicicleta está (zone_for_point), ou null se estiver fora de todas
     * @return os alertas novos (normalmente nenhum; sempre nenhum se a leitura for antiga)
     */
    public synchronized List<AlertEvent> onTelemetry(TelemetryReading reading, ZoneLocator.ZoneMatch zone) {
        if (!isCurrent(reading)) {
            return List.of();
        }
        BikeState state = bikes.computeIfAbsent(reading.bikeId(), id -> new BikeState());
        state.lastSeen = clock.instant();
        state.connectionLost = false;
        state.zoneCode = zone == null ? null : zone.code();

        List<AlertEvent> alerts = new ArrayList<>();

        BatteryBand band = bandOf(reading.batteryLevel());
        if (band.compareTo(state.battery) > 0) {
            alerts.add(AlertEvent.of(reading.bikeId(), reading.timestamp(), AlertEvent.LOW_BATTERY,
                    band == BatteryBand.CRITICAL ? AlertEvent.CRITICAL : AlertEvent.WARNING,
                    state.zoneCode, "Low battery (" + reading.batteryLevel() + "%)"));
        }
        // Se a bateria subir (carregada/trocada), a banda desce e a próxima descida volta a gerar alerta.
        state.battery = band;

        String restricted = zone != null && zone.restricted() ? zone.code() : null;
        if (restricted != null && !restricted.equals(state.restrictedZone)) {
            alerts.add(AlertEvent.of(reading.bikeId(), reading.timestamp(), AlertEvent.UNAUTHORIZED_ZONE,
                    AlertEvent.WARNING, restricted, "Entered restricted zone (" + restricted + ")"));
        }
        state.restrictedZone = restricted;

        return alerts;
    }

    /** Procura bicicletas sem telemetria há mais de {@code connectionTimeout}. Chamado periodicamente. */
    public synchronized List<AlertEvent> checkConnections() {
        Instant now = clock.instant();
        List<AlertEvent> alerts = new ArrayList<>();
        bikes.forEach((bikeId, state) -> {
            if (!state.connectionLost && Duration.between(state.lastSeen, now).compareTo(connectionTimeout) > 0) {
                state.connectionLost = true;
                alerts.add(AlertEvent.of(bikeId, now.toEpochMilli(), AlertEvent.CONNECTION_LOST, AlertEvent.INFO,
                        state.zoneCode, "No telemetry for " + describe(connectionTimeout)));
            }
        });
        return alerts;
    }

    private static BatteryBand bandOf(int batteryLevel) {
        if (batteryLevel < CRITICAL_BATTERY_PCT) {
            return BatteryBand.CRITICAL;
        }
        return batteryLevel < LOW_BATTERY_PCT ? BatteryBand.LOW : BatteryBand.OK;
    }

    private static String describe(Duration duration) {
        return duration.toSeconds() % 60 == 0 ? duration.toMinutes() + " min" : duration.toSeconds() + " s";
    }
}
