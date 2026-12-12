package ec.edu.uce.crowdflow.venue.domain.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Published on the Kafka topic venue.changed. eventId lets consumers ignore duplicates
 * (idempotent consumer); venueId is the message key so events of one venue stay ordered.
 */
public record VenueChangedEvent(UUID eventId, Type type, UUID venueId, Instant occurredAt, Map<String, Object> data) {

    public enum Type {
        VENUE_CREATED,
        VENUE_DELETED,
        ZONE_ADDED,
        EXIT_ADDED,
        CONNECTION_ADDED
    }

    public static VenueChangedEvent of(Type type, UUID venueId, Instant occurredAt, Map<String, Object> data) {
        return new VenueChangedEvent(UUID.randomUUID(), type, venueId, occurredAt, Map.copyOf(data));
    }
}
