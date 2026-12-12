package ec.edu.uce.crowdflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Functional test of WF3's trigger: registering a user publishes user.created on a real Kafka broker
 * (Testcontainers), after the registration committed in a real PostgreSQL.
 */
@Testcontainers
@SpringBootTest(properties = "crowdflow.events.enabled=true")
class UserCreatedEventIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.4-alpine");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    @Autowired
    RegisterUserUseCase registerUser;

    @Test
    void registeringAUserPublishesUserCreated() throws Exception {
        User ana = registerUser.register(new RegisterUserCommand("ana@uce.edu.ec", "secret-123", "Ana Pérez",
                Set.of(Role.VENUE_ADMIN)));

        List<ConsumerRecord<String, String>> records = readTopic("user.created", Duration.ofSeconds(20));

        assertThat(records).anySatisfy(event -> {
            assertThat(event.key()).isEqualTo(ana.id().toString());
            JsonNode payload = readJson(event.value());
            assertThat(payload.get("type").asText()).isEqualTo("USER_CREATED");
            assertThat(payload.get("email").asText()).isEqualTo("ana@uce.edu.ec");
        });
    }

    private static List<ConsumerRecord<String, String>> readTopic(String topic, Duration timeout) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        List<ConsumerRecord<String, String>> records = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer =
                new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            long deadline = System.nanoTime() + timeout.toNanos();
            while (records.isEmpty() && System.nanoTime() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(records::add);
            }
        }
        return records;
    }

    private static JsonNode readJson(String value) {
        try {
            return new ObjectMapper().readTree(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
