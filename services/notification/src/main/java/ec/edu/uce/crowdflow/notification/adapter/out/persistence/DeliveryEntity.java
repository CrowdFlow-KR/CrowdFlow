package ec.edu.uce.crowdflow.notification.adapter.out.persistence;

import ec.edu.uce.crowdflow.notification.domain.model.Delivery;
import ec.edu.uce.crowdflow.notification.domain.model.DeliveryStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "deliveries")
class DeliveryEntity {

    @Id
    @Column(name = "alert_id")
    UUID alertId;
    @Column(name = "venue_id")
    UUID venueId;
    String title;
    String body;
    String severity;
    @Enumerated(EnumType.STRING)
    DeliveryStatus status;
    int channels;
    int attempts;
    @Column(name = "last_error")
    String lastError;
    @Column(name = "received_at")
    Instant receivedAt;
    @Column(name = "finished_at")
    Instant finishedAt;

    protected DeliveryEntity() {
    }

    static DeliveryEntity from(Delivery d) {
        DeliveryEntity e = new DeliveryEntity();
        e.alertId = d.alertId();
        e.venueId = d.venueId();
        e.title = d.title();
        e.body = d.body();
        e.severity = d.severity();
        e.status = d.status();
        e.channels = d.channels();
        e.attempts = d.attempts();
        e.lastError = d.lastError();
        e.receivedAt = d.receivedAt();
        e.finishedAt = d.finishedAt();
        return e;
    }

    Delivery toDomain() {
        return new Delivery(alertId, venueId, title, body, severity, status, channels, attempts, lastError, receivedAt,
                finishedAt);
    }
}
