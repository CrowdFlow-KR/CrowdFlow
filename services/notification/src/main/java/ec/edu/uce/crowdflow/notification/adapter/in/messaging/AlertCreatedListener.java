package ec.edu.uce.crowdflow.notification.adapter.in.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.uce.crowdflow.notification.application.port.in.HandleAlertUseCase;
import ec.edu.uce.crowdflow.notification.domain.model.AlertNotice;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;

/** alert.created in. Unreadable events are logged and skipped so they do not block the partition. */
public class AlertCreatedListener {

    private static final Logger log = LoggerFactory.getLogger(AlertCreatedListener.class);

    private final HandleAlertUseCase alerts;
    private final ObjectMapper json;

    public AlertCreatedListener(HandleAlertUseCase alerts, ObjectMapper json) {
        this.alerts = alerts;
        this.json = json;
    }

    @KafkaListener(topics = "${crowdflow.topics.alert-created}", groupId = "notification")
    public void onAlertCreated(String message) {
        AlertNotice notice;
        try {
            JsonNode event = json.readTree(message);
            notice = new AlertNotice(UUID.fromString(event.get("alertId").asText()),
                    UUID.fromString(event.get("venueId").asText()), event.path("zoneName").asText("unknown zone"),
                    event.get("severity").asText(), event.get("message").asText());
        } catch (Exception e) {
            log.error("Skipping unreadable alert.created event: {}", message, e);
            return;
        }
        alerts.handle(notice);
    }
}
