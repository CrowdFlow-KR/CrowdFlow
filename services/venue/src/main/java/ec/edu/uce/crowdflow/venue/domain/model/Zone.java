package ec.edu.uce.crowdflow.venue.domain.model;

import java.util.Objects;
import java.util.UUID;

/**
 * An area of a venue watched by cameras. An alert is raised when the occupancy
 * reaches alertThresholdPercent of the zone capacity.
 */
public record Zone(UUID id, UUID venueId, String name, int capacity, int alertThresholdPercent) {

    public Zone {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(venueId, "venueId");
        name = Venue.requireText(name, "name");
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be greater than 0");
        }
        if (alertThresholdPercent < 1 || alertThresholdPercent > 100) {
            throw new IllegalArgumentException("alertThresholdPercent must be between 1 and 100");
        }
    }

    public static Zone create(UUID venueId, String name, int capacity, int alertThresholdPercent) {
        return new Zone(UUID.randomUUID(), venueId, name, capacity, alertThresholdPercent);
    }

    /** Number of people at which the zone triggers an alert. */
    public int alertOccupancy() {
        return (int) Math.ceil(capacity * alertThresholdPercent / 100.0);
    }
}
