package ec.edu.uce.crowdflow.venue.domain.model;

import java.util.Objects;
import java.util.UUID;

/**
 * An area of a venue watched by cameras (RF-08). The area lets the density service turn a head count
 * into people per m². An alert is raised when the occupancy reaches alertThresholdPercent of the capacity.
 */
public record Zone(UUID id, UUID venueId, String name, int capacity, double areaSquareMeters,
        int alertThresholdPercent) {

    public Zone {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(venueId, "venueId");
        name = Venue.requireText(name, "name");
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be greater than 0");
        }
        if (!(areaSquareMeters > 0) || Double.isInfinite(areaSquareMeters)) {
            throw new IllegalArgumentException("areaSquareMeters must be greater than 0");
        }
        if (alertThresholdPercent < 1 || alertThresholdPercent > 100) {
            throw new IllegalArgumentException("alertThresholdPercent must be between 1 and 100");
        }
    }

    public static Zone create(UUID venueId, String name, int capacity, double areaSquareMeters,
            int alertThresholdPercent) {
        return new Zone(UUID.randomUUID(), venueId, name, capacity, areaSquareMeters, alertThresholdPercent);
    }

    /** Number of people at which the zone triggers an alert (rounded up: never later than the threshold). */
    public int alertOccupancy() {
        return (int) Math.ceil(capacity * alertThresholdPercent / 100.0);
    }

    /** People per m² when the zone is full. */
    public double maxDensity() {
        return capacity / areaSquareMeters;
    }
}
