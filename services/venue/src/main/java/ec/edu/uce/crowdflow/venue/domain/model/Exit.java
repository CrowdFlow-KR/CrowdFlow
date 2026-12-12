package ec.edu.uce.crowdflow.venue.domain.model;

import java.util.Objects;
import java.util.UUID;

/**
 * A way out of a zone (RF-09). capacityPerMinute is how many people can go through it per minute;
 * the evacuation service uses it to spread people over the exits.
 */
public record Exit(UUID id, UUID venueId, UUID zoneId, String name, int capacityPerMinute) {

    public Exit {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(venueId, "venueId");
        Objects.requireNonNull(zoneId, "zoneId");
        name = Venue.requireText(name, "name");
        if (capacityPerMinute <= 0) {
            throw new IllegalArgumentException("capacityPerMinute must be greater than 0");
        }
    }

    public static Exit create(UUID venueId, UUID zoneId, String name, int capacityPerMinute) {
        return new Exit(UUID.randomUUID(), venueId, zoneId, name, capacityPerMinute);
    }
}
