package pt.ua.kinetiq.telemetry.processing;

import org.apache.kafka.clients.admin.AdminClient;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Component("kafkaHealthIndicator")
public class KafkaHealthIndicator implements HealthIndicator, DisposableBean {
    private final AdminClient admin;

    public KafkaHealthIndicator(KafkaAdmin kafkaAdmin) {
        this.admin = AdminClient.create(kafkaAdmin.getConfigurationProperties());
    }

    @Override
    public Health health() {
        try {
            if (admin.describeCluster().nodes().get(2, TimeUnit.SECONDS).isEmpty()) {
                return Health.down().withDetail("reason", "no Kafka brokers").build();
            }
            return Health.up().build();
        } catch (Exception error) {
            return Health.down(error).build();
        }
    }

    @Override
    public void destroy() {
        admin.close(Duration.ofSeconds(2));
    }
}
