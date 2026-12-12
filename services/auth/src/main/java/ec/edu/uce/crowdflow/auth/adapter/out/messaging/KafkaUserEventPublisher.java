package ec.edu.uce.crowdflow.auth.adapter.out.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.uce.crowdflow.auth.application.port.out.UserEventPublisher;
import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Publishes {@code user.created} on Kafka, keyed by user id, once the registration has committed: a
 * rolled-back registration never announces a user that does not exist. The welcome flow is not critical,
 * so delivery is at most once and a broker failure is only logged (ADR-13).
 */
class KafkaUserEventPublisher implements UserEventPublisher {

    static final String USER_CREATED = "USER_CREATED";

    private static final Logger log = LoggerFactory.getLogger(KafkaUserEventPublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final Clock clock;
    private final String topic;

    KafkaUserEventPublisher(KafkaTemplate<String, String> kafka, ObjectMapper json, Clock clock, String topic) {
        this.kafka = kafka;
        this.json = json;
        this.clock = clock;
        this.topic = topic;
    }

    @Override
    public void userRegistered(User user) {
        String payload = payload(user);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(user, payload);
                }
            });
        } else {
            send(user, payload);
        }
    }

    private void send(User user, String payload) {
        try {
            kafka.send(topic, user.id().toString(), payload).whenComplete((result, error) -> {
                if (error != null) {
                    log.warn("user.created for {} not published: {}", user.id(), error.getMessage());
                } else {
                    log.info("user.created published for {}", user.id());
                }
            });
        } catch (RuntimeException e) {
            log.warn("user.created for {} not published: {}", user.id(), e.getMessage());
        }
    }

    String payload(User user) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", UUID.randomUUID().toString());
        event.put("type", USER_CREATED);
        event.put("occurredAt", clock.instant().toString());
        event.put("userId", user.id().toString());
        event.put("email", user.email());
        event.put("fullName", user.fullName());
        event.put("roles", user.roles().stream().map(Role::name).sorted().toList());
        try {
            return json.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("user.created payload could not be written", e);
        }
    }
}
