package ec.edu.uce.crowdflow.notification.adapter.out.persistence;

import ec.edu.uce.crowdflow.notification.domain.model.Channel;
import ec.edu.uce.crowdflow.notification.domain.model.ChannelType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_channels")
class ChannelEntity {

    @Id
    UUID id;
    @Column(name = "venue_id")
    UUID venueId;
    @Enumerated(EnumType.STRING)
    ChannelType type;
    String target;
    @Column(name = "created_at")
    Instant createdAt;

    protected ChannelEntity() {
    }

    static ChannelEntity from(Channel c) {
        ChannelEntity e = new ChannelEntity();
        e.id = c.id();
        e.venueId = c.venueId();
        e.type = c.type();
        e.target = c.target();
        e.createdAt = c.createdAt();
        return e;
    }

    Channel toDomain() {
        return new Channel(id, venueId, type, target, createdAt);
    }
}
