package ec.edu.uce.crowdflow.alert.adapter.in.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.uce.crowdflow.alert.application.port.in.NotificationOutcomeUseCase;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;

/**
 * Saga replies (choreography): notification.sent closes the saga, notification.failed triggers the
 * compensation in the alert. Unreadable messages are logged and skipped so they do not block the partition.
 */
public class NotificationOutcomeListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationOutcomeListener.class);

    private final NotificationOutcomeUseCase outcomes;
    private final ObjectMapper json;

    public NotificationOutcomeListener(NotificationOutcomeUseCase outcomes, ObjectMapper json) {
        this.outcomes = outcomes;
        this.json = json;
    }

    @KafkaListener(topics = "${crowdflow.topics.notification-sent}", groupId = "alert")
    public void sent(String message) {
        read(message, event -> outcomes.notificationSent(alertId(event)));
    }

    @KafkaListener(topics = "${crowdflow.topics.notification-failed}", groupId = "alert")
    public void failed(String message) {
        read(message, event -> outcomes.notificationFailed(alertId(event), event.path("reason").asText("unknown")));
    }

    private void read(String message, Consumer<JsonNode> handler) {
        try {
            handler.accept(json.readTree(message));
        } catch (Exception e) {
            log.error("Skipping unreadable notification outcome: {}", message, e);
        }
    }

    private static UUID alertId(JsonNode event) {
        return UUID.fromString(event.get("alertId").asText());
    }
}
