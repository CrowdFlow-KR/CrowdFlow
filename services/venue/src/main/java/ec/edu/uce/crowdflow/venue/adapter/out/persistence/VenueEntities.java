package ec.edu.uce.crowdflow.venue.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** JPA mappings. They stay in the adapter so the domain does not depend on JPA. */
final class VenueEntities {

    private VenueEntities() {
    }

    @Entity
    @Table(name = "venues")
    static class VenueEntity {
        @Id
        UUID id;
        @Column(nullable = false)
        String name;
        String address;
        @Column(nullable = false)
        int capacity;
        @Column(name = "created_at", nullable = false)
        Instant createdAt;

        protected VenueEntity() {
        }

        VenueEntity(UUID id, String name, String address, int capacity, Instant createdAt) {
            this.id = id;
            this.name = name;
            this.address = address;
            this.capacity = capacity;
            this.createdAt = createdAt;
        }
    }

    @Entity
    @Table(name = "zones")
    static class ZoneEntity {
        @Id
        UUID id;
        @Column(name = "venue_id", nullable = false)
        UUID venueId;
        @Column(nullable = false)
        String name;
        @Column(nullable = false)
        int capacity;
        @Column(name = "alert_threshold_percent", nullable = false)
        int alertThresholdPercent;

        protected ZoneEntity() {
        }

        ZoneEntity(UUID id, UUID venueId, String name, int capacity, int alertThresholdPercent) {
            this.id = id;
            this.venueId = venueId;
            this.name = name;
            this.capacity = capacity;
            this.alertThresholdPercent = alertThresholdPercent;
        }
    }

    @Entity
    @Table(name = "exits")
    static class ExitEntity {
        @Id
        UUID id;
        @Column(name = "venue_id", nullable = false)
        UUID venueId;
        @Column(name = "zone_id", nullable = false)
        UUID zoneId;
        @Column(nullable = false)
        String name;
        @Column(name = "width_cm", nullable = false)
        int widthCm;

        protected ExitEntity() {
        }

        ExitEntity(UUID id, UUID venueId, UUID zoneId, String name, int widthCm) {
            this.id = id;
            this.venueId = venueId;
            this.zoneId = zoneId;
            this.name = name;
            this.widthCm = widthCm;
        }
    }
}
