package ec.edu.uce.crowdflow.alert.domain.model;

import java.util.Objects;
import java.util.UUID;

/** What the alert service needs to know about a zone; the venue service owns it. */
public record ZoneCapacity(UUID venueId, UUID zoneId, String name, int capacity, int alertOccupancy) {

    public ZoneCapacity {
        Objects.requireNonNull(venueId, "venueId");
        Objects.requireNonNull(zoneId, "zoneId");
        Objects.requireNonNull(name, "name");
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be greater than 0");
        }
        if (alertOccupancy <= 0 || alertOccupancy > capacity) {
            throw new IllegalArgumentException("alertOccupancy must be between 1 and the capacity");
        }
    }
}
