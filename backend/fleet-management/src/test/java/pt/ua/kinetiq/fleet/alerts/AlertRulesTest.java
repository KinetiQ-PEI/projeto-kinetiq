package pt.ua.kinetiq.fleet.alerts;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AlertRulesTest {

    private static final String BIKE = "MB-2026-001";
    private static final ZoneLocator.ZoneMatch HUB = new ZoneLocator.ZoneMatch("LIBRARY_HUB", false);
    private static final ZoneLocator.ZoneMatch SITE = new ZoneLocator.ZoneMatch("CONSTRUCTION_SITE", true);

    /** Relógio que os testes fazem avançar. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-08T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private MutableClock clock;
    private AlertRules rules;

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        rules = new AlertRules(clock, Duration.ofMinutes(2), Duration.ofMinutes(1));
    }

    private List<AlertEvent> telemetry(String bikeId, int battery, ZoneLocator.ZoneMatch zone) {
        return rules.onTelemetry(new TelemetryReading(bikeId, clock.instant().toEpochMilli(), 40.64, -8.65, battery), zone);
    }

    private List<AlertEvent> telemetry(int battery, ZoneLocator.ZoneMatch zone) {
        return telemetry(BIKE, battery, zone);
    }

    // ---------------------------------------------------------------- LOW_BATTERY

    @Test
    void batteryAtOrAboveFifteenPercentGivesNoAlert() {
        assertThat(telemetry(100, HUB)).isEmpty();
        assertThat(telemetry(15, HUB)).isEmpty();
    }

    @Test
    void batteryBelowFifteenPercentIsAWarning() {
        List<AlertEvent> alerts = telemetry(14, HUB);

        assertThat(alerts).singleElement().satisfies(a -> {
            assertThat(a.alertType()).isEqualTo("LOW_BATTERY");
            assertThat(a.severity()).isEqualTo("WARNING");
            assertThat(a.bikeId()).isEqualTo(BIKE);
            assertThat(a.zoneId()).isEqualTo("LIBRARY_HUB");
            assertThat(a.details()).isEqualTo("Low battery (14%)");
            assertThat(a.schemaVersion()).isEqualTo("1.0");
            assertThat(a.alertId()).isNotNull();
            assertThat(a.timestamp()).isEqualTo(clock.instant().toEpochMilli());
        });
    }

    @Test
    void batteryBelowFivePercentIsCritical() {
        telemetry(10, HUB);

        assertThat(telemetry(4, HUB)).singleElement().satisfies(a -> {
            assertThat(a.alertType()).isEqualTo("LOW_BATTERY");
            assertThat(a.severity()).isEqualTo("CRITICAL");
        });
    }

    @Test
    void droppingStraightBelowFivePercentGivesOnlyTheCriticalAlert() {
        telemetry(20, HUB);

        assertThat(telemetry(3, HUB)).singleElement()
                .satisfies(a -> assertThat(a.severity()).isEqualTo("CRITICAL"));
    }

    @Test
    void lowBatteryIsNotRepeatedWhileItStaysLow() {
        assertThat(telemetry(14, HUB)).hasSize(1);
        assertThat(telemetry(13, HUB)).isEmpty();
        assertThat(telemetry(12, HUB)).isEmpty();
        assertThat(telemetry(4, HUB)).hasSize(1);
        assertThat(telemetry(3, HUB)).isEmpty();
        assertThat(telemetry(0, HUB)).isEmpty();
    }

    @Test
    void anotherDropBelowTheLimitAfterRechargingGivesANewAlert() {
        assertThat(telemetry(14, HUB)).hasSize(1);
        assertThat(telemetry(100, HUB)).isEmpty();

        assertThat(telemetry(14, HUB)).singleElement()
                .satisfies(a -> assertThat(a.severity()).isEqualTo("WARNING"));
    }

    @Test
    void batteryIsTrackedPerBike() {
        assertThat(telemetry("MB-2026-001", 14, HUB)).hasSize(1);
        assertThat(telemetry("MB-2026-002", 14, HUB)).hasSize(1);
    }

    // ---------------------------------------------------------------- UNAUTHORIZED_ZONE

    @Test
    void enteringARestrictedZoneGivesAWarningWithTheZoneCode() {
        assertThat(telemetry(80, HUB)).isEmpty();

        assertThat(telemetry(80, SITE)).singleElement().satisfies(a -> {
            assertThat(a.alertType()).isEqualTo("UNAUTHORIZED_ZONE");
            assertThat(a.severity()).isEqualTo("WARNING");
            assertThat(a.zoneId()).isEqualTo("CONSTRUCTION_SITE");
        });
    }

    @Test
    void zonesThatAreNotRestrictedGiveNoAlert() {
        assertThat(telemetry(80, HUB)).isEmpty();
        assertThat(telemetry(80, new ZoneLocator.ZoneMatch("CAMPUS_AVEIRO", false))).isEmpty();
        assertThat(telemetry(80, null)).isEmpty();
    }

    @Test
    void restrictedZoneAlertIsNotRepeatedWhileTheBikeStaysInside() {
        assertThat(telemetry(80, SITE)).hasSize(1);
        assertThat(telemetry(80, SITE)).isEmpty();
        assertThat(telemetry(80, SITE)).isEmpty();
    }

    @Test
    void reEnteringTheRestrictedZoneGivesANewAlert() {
        assertThat(telemetry(80, SITE)).hasSize(1);
        assertThat(telemetry(80, HUB)).isEmpty();

        assertThat(telemetry(80, SITE)).hasSize(1);
    }

    @Test
    void lowBatteryInsideARestrictedZoneGivesBothAlerts() {
        assertThat(telemetry(10, SITE))
                .extracting(AlertEvent::alertType)
                .containsExactlyInAnyOrder("LOW_BATTERY", "UNAUTHORIZED_ZONE");
    }

    // ---------------------------------------------------------------- Telemetria antiga

    private List<AlertEvent> telemetryFrom(Duration ago, int battery, ZoneLocator.ZoneMatch zone) {
        long timestamp = clock.instant().minus(ago).toEpochMilli();
        return rules.onTelemetry(new TelemetryReading(BIKE, timestamp, 40.64, -8.65, battery), zone);
    }

    @Test
    void oldReadingsGiveNoAlerts() {
        assertThat(telemetryFrom(Duration.ofMinutes(5), 3, SITE)).isEmpty();
        assertThat(telemetryFrom(Duration.ofHours(3), 3, SITE)).isEmpty();
    }

    @Test
    void readingsUpToTheMaximumAgeStillCount() {
        assertThat(telemetryFrom(Duration.ofSeconds(60), 80, SITE)).singleElement()
                .satisfies(a -> assertThat(a.alertType()).isEqualTo("UNAUTHORIZED_ZONE"));
    }

    @Test
    void afterABacklogTheFirstCurrentReadingStillAlertsIfTheSituationContinues() {
        telemetryFrom(Duration.ofMinutes(10), 80, SITE);
        telemetryFrom(Duration.ofMinutes(9), 80, SITE);

        assertThat(telemetry(80, SITE)).singleElement()
                .satisfies(a -> assertThat(a.alertType()).isEqualTo("UNAUTHORIZED_ZONE"));
    }

    @Test
    void aSituationThatEndedDuringTheBacklogGivesNoAlert() {
        telemetryFrom(Duration.ofMinutes(10), 80, SITE);

        assertThat(telemetry(80, HUB)).isEmpty();
    }

    // ---------------------------------------------------------------- CONNECTION_LOST

    @Test
    void noAlertBeforeTwoMinutesWithoutTelemetry() {
        telemetry(80, HUB);
        clock.advance(Duration.ofMinutes(2));

        assertThat(rules.checkConnections()).isEmpty();
    }

    @Test
    void moreThanTwoMinutesWithoutTelemetryIsConnectionLost() {
        telemetry(80, HUB);
        clock.advance(Duration.ofMinutes(2).plusSeconds(1));

        assertThat(rules.checkConnections()).singleElement().satisfies(a -> {
            assertThat(a.alertType()).isEqualTo("CONNECTION_LOST");
            assertThat(a.severity()).isEqualTo("INFO");
            assertThat(a.bikeId()).isEqualTo(BIKE);
            assertThat(a.zoneId()).isEqualTo("LIBRARY_HUB");
            assertThat(a.timestamp()).isEqualTo(clock.instant().toEpochMilli());
        });
    }

    @Test
    void connectionLostIsNotRepeatedWhileTheBikeStaysSilent() {
        telemetry(80, HUB);
        clock.advance(Duration.ofMinutes(3));
        assertThat(rules.checkConnections()).hasSize(1);

        clock.advance(Duration.ofMinutes(10));
        assertThat(rules.checkConnections()).isEmpty();
    }

    @Test
    void connectionLostAgainAfterTheBikeComesBackAndGoesSilentAgain() {
        telemetry(80, HUB);
        clock.advance(Duration.ofMinutes(3));
        assertThat(rules.checkConnections()).hasSize(1);

        telemetry(80, HUB);
        assertThat(rules.checkConnections()).isEmpty();

        clock.advance(Duration.ofMinutes(3));
        assertThat(rules.checkConnections()).hasSize(1);
    }

    @Test
    void onlySilentBikesGetConnectionLost() {
        telemetry("MB-2026-001", 80, HUB);
        clock.advance(Duration.ofMinutes(2));
        telemetry("MB-2026-002", 80, HUB);
        clock.advance(Duration.ofSeconds(30));

        assertThat(rules.checkConnections()).singleElement()
                .satisfies(a -> assertThat(a.bikeId()).isEqualTo("MB-2026-001"));
    }

    @Test
    void eachAlertHasItsOwnId() {
        AlertEvent first = telemetry("MB-2026-001", 14, HUB).get(0);
        AlertEvent second = telemetry("MB-2026-002", 14, HUB).get(0);

        assertThat(first.alertId()).isNotEqualTo(second.alertId());
    }
}
