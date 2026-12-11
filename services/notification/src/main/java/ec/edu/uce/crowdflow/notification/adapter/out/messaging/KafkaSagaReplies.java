package ec.edu.uce.crowdflow.notification.adapter.out.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.uce.crowdflow.notification.application.port.out.SagaReplies;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import org.springframework.kafka.core.KafkaTemplate;

/** notification.sent and notification.failed, keyed by alertId. Sent synchronously: the reply must not get lost. */
public class KafkaSagaReplies implements SagaReplies {

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final String sentTopic;
    private final String failedTopic;

    public KafkaSagaReplies(KafkaTemplate<String, String> kafka, ObjectMapper json, String sentTopic, String failedTopic) {
        this.kafka = kafka;
        this.json = json;
        this.sentTopic = sentTopic;
        this.failedTopic = failedTopic;
    }

    @Override
    public void sent(UUID alertId, int channels) {
        Map<String, Object> event = event(alertId);
        event.put("channels", channels);
        publish(sentTopic, alertId, event);
    }

    @Override
    public void failed(UUID alertId, String reason) {
        Map<String, Object> event = event(alertId);
        event.put("reason", reason);
        publish(failedTopic, alertId, event);
    }

    private static Map<String, Object> event(UUID alertId) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", UUID.randomUUID());
        event.put("alertId", alertId);
        event.put("occurredAt", Instant.now().toString());
        return event;
    }

    private void publish(String topic, UUID alertId, Map<String, Object> event) {
        try {
            kafka.send(topic, alertId.toString(), json.writeValueAsString(event)).get();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Saga reply for alert " + alertId + " was not published", e);
        }
    }
}
