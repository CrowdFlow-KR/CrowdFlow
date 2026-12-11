package ec.edu.uce.crowdflow.notification.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Delivery log (RF-28), keyed by the alert id: an alert.created event Kafka delivers twice is sent
 * once (idempotent consumer).
 */
public record Delivery(UUID alertId, UUID venueId, String title, String body, String severity,
        DeliveryStatus status, int channels, int attempts, String lastError, Instant receivedAt, Instant finishedAt) {

    public static Delivery received(AlertNotice notice, Instant now) {
        return new Delivery(notice.alertId(), notice.venueId(), notice.title(), notice.message(), notice.severity(),
                DeliveryStatus.RECEIVED, 0, 0, null, now, null);
    }

    public Delivery sent(int channelCount, int attemptsMade, Instant now) {
        return new Delivery(alertId, venueId, title, body, severity, DeliveryStatus.SENT, channelCount,
                attempts + attemptsMade, null, receivedAt, now);
    }

    public Delivery failed(String error, int attemptsMade, Instant now) {
        String reason = error == null ? "unknown error" : error.substring(0, Math.min(500, error.length()));
        return new Delivery(alertId, venueId, title, body, severity, DeliveryStatus.FAILED, 0,
                attempts + attemptsMade, reason, receivedAt, now);
    }

    public boolean isDone() {
        return status != DeliveryStatus.RECEIVED;
    }
}
