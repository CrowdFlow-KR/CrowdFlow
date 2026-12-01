package ec.edu.uce.crowdflow.venue.domain.model;

import java.util.Objects;
import java.util.UUID;

/**
 * A walkable passage between two zones (RF-10). People can walk it both ways, so A-B and B-A
 * are the same connection. The evacuation service turns it into a CONNECTS edge of the route graph.
 */
public record Connection(UUID id, UUID venueId, UUID fromZoneId, UUID toZoneId, double distanceMeters,
        double widthMeters) {

    public Connection {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(venueId, "venueId");
        Objects.requireNonNull(fromZoneId, "fromZoneId");
        Objects.requireNonNull(toZoneId, "toZoneId");
        if (fromZoneId.equals(toZoneId)) {
            throw new IllegalArgumentException("a zone cannot be connected to itself");
        }
        requirePositive(distanceMeters, "distanceMeters");
        requirePositive(widthMeters, "widthMeters");
    }

    public static Connection create(UUID venueId, UUID fromZoneId, UUID toZoneId, double distanceMeters,
            double widthMeters) {
        return new Connection(UUID.randomUUID(), venueId, fromZoneId, toZoneId, distanceMeters, widthMeters);
    }

    /** True when this connection joins the two zones, in either direction. */
    public boolean joins(UUID zoneA, UUID zoneB) {
        return (fromZoneId.equals(zoneA) && toZoneId.equals(zoneB))
                || (fromZoneId.equals(zoneB) && toZoneId.equals(zoneA));
    }

    /** The zone at the other end, or null if the zone is not part of this connection. */
    public UUID otherEnd(UUID zoneId) {
        if (fromZoneId.equals(zoneId)) {
            return toZoneId;
        }
        return toZoneId.equals(zoneId) ? fromZoneId : null;
    }

    private static void requirePositive(double value, String field) {
        if (!(value > 0) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(field + " must be greater than 0");
        }
    }
}
