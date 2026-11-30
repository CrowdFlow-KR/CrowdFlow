package ec.edu.uce.crowdflow.venue.domain.model;

import java.util.Objects;
import java.util.UUID;

/** A way out of a zone. Used by the evacuation service to build the venue graph. */
public record Exit(UUID id, UUID venueId, UUID zoneId, String name, int widthCm) {

    public Exit {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(venueId, "venueId");
        Objects.requireNonNull(zoneId, "zoneId");
        name = Venue.requireText(name, "name");
        if (widthCm <= 0) {
            throw new IllegalArgumentException("widthCm must be greater than 0");
        }
    }

    public static Exit create(UUID venueId, UUID zoneId, String name, int widthCm) {
        return new Exit(UUID.randomUUID(), venueId, zoneId, name, widthCm);
    }
}
