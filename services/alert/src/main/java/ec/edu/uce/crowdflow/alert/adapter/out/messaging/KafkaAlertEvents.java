package ec.edu.uce.crowdflow.alert.adapter.out.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.uce.crowdflow.alert.application.port.out.AlertEvents;
import ec.edu.uce.crowdflow.alert.domain.model.Alert;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * alert.created, keyed by venueId. A failed send is logged and not thrown: the alert is already saved
 * and visible on the dashboard, and its notificationStatus stays PENDING so it can be spotted.
 */
public class KafkaAlertEvents implements AlertEvents {

    private static final Logger log = LoggerFactory.getLogger(KafkaAlertEvents.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final String topic;

    public KafkaAlertEvents(KafkaTemplate<String, String> kafka, ObjectMapper json, String topic) {
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
    }

    @Override
    public void alertCreated(Alert alert) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", UUID.randomUUID());
        event.put("alertId", alert.id());
        event.put("venueId", alert.venueId());
        event.put("zoneId", alert.zoneId());
        event.put("zoneName", alert.zoneName());
        event.put("severity", alert.severity());
        event.put("occupancy", alert.occupancy());
        event.put("capacity", alert.capacity());
        event.put("message", alert.message());
        event.put("occurredAt", Instant.now().toString());
        try {
            kafka.send(topic, alert.venueId().toString(), json.writeValueAsString(event))
                    .whenComplete((result, error) -> {
                        if (error != null) {
                            log.error("alert.created for alert {} was not published", alert.id(), error);
                        }
                    });
        } catch (JsonProcessingException | RuntimeException e) {
            log.error("alert.created for alert {} was not published", alert.id(), e);
        }
    }
}
