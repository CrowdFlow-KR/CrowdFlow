package ec.edu.uce.crowdflow.venue.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** A monitored place (stadium, mall, campus building). Capacity is the maximum number of people. */
public record Venue(UUID id, String name, String address, int capacity, Instant createdAt) {

    public Venue {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(createdAt, "createdAt");
        name = requireText(name, "name");
        address = address == null ? null : address.trim();
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be greater than 0");
        }
    }

    public static Venue create(String name, String address, int capacity, Instant now) {
        return new Venue(UUID.randomUUID(), name, address, capacity, now);
    }

    static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }
}
