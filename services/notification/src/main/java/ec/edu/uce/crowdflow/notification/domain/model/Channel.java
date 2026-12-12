package ec.edu.uce.crowdflow.notification.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Where the alerts of a venue are sent (RF-28). venueId null means every venue (the security chief).
 * target is an email address or a Telegram chat id.
 */
public record Channel(UUID id, UUID venueId, ChannelType type, String target, Instant createdAt) {

    public Channel {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(createdAt, "createdAt");
        target = target == null ? "" : target.strip();
        boolean valid = switch (type) {
            case EMAIL -> target.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
            case TELEGRAM -> target.matches("^-?\\d{5,20}$") || target.matches("^@[A-Za-z0-9_]{5,32}$");
        };
        if (!valid) {
            throw new IllegalArgumentException(type == ChannelType.EMAIL
                    ? "Enter a valid email address"
                    : "A Telegram target is a numeric chat id or an @channel name");
        }
    }

    public static Channel create(UUID venueId, ChannelType type, String target, Instant now) {
        return new Channel(UUID.randomUUID(), venueId, type, target, now);
    }
}
