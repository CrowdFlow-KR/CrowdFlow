package ec.edu.uce.crowdflow.alert.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A zone over its alert threshold (RF-27). Life cycle: OPEN, ACKNOWLEDGED by an operator, RESOLVED.
 * notificationStatus tracks the saga with the notification service.
 */
public record Alert(
        UUID id,
        UUID venueId,
        UUID zoneId,
        String zoneName,
        Severity severity,
        int occupancy,
        int capacity,
        AlertStatus status,
        NotificationStatus notificationStatus,
        Instant openedAt,
        String acknowledgedBy,
        Instant acknowledgedAt,
        Instant resolvedAt) {

    public Alert {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(venueId, "venueId");
        Objects.requireNonNull(zoneId, "zoneId");
        Objects.requireNonNull(zoneName, "zoneName");
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(notificationStatus, "notificationStatus");
        Objects.requireNonNull(openedAt, "openedAt");
        if (occupancy < 0) {
            throw new IllegalArgumentException("occupancy cannot be negative");
        }
    }

    /** Factory: every new alert starts OPEN with its notification PENDING. */
    public static Alert open(ZoneCapacity zone, Severity severity, int occupancy, Instant now) {
        return new Alert(UUID.randomUUID(), zone.venueId(), zone.zoneId(), zone.name(), severity, occupancy,
                zone.capacity(), AlertStatus.OPEN, NotificationStatus.PENDING, now, null, null, null);
    }

    public boolean isActive() {
        return status != AlertStatus.RESOLVED;
    }

    public String message() {
        return "Zone " + zoneName + " has " + occupancy + " of " + capacity + " people (" + severity + ")";
    }

    /** The operator has seen it and is acting. Only an OPEN alert can be acknowledged. */
    public Alert acknowledge(String operator, Instant now) {
        if (status != AlertStatus.OPEN) {
            throw new IllegalStateException("Only an open alert can be acknowledged (this one is " + status + ")");
        }
        return new Alert(id, venueId, zoneId, zoneName, severity, occupancy, capacity, AlertStatus.ACKNOWLEDGED,
                notificationStatus, openedAt, operator, now, null);
    }

    public Alert resolve(Instant now) {
        if (status == AlertStatus.RESOLVED) {
            throw new IllegalStateException("The alert is already resolved");
        }
        return new Alert(id, venueId, zoneId, zoneName, severity, occupancy, capacity, AlertStatus.RESOLVED,
                notificationStatus, openedAt, acknowledgedBy, acknowledgedAt, now);
    }

    /** A newer reading of the same zone: keeps the alert, updates the count and raises the severity if needed. */
    public Alert update(Severity newSeverity, int newOccupancy) {
        Severity higher = newSeverity.compareTo(severity) > 0 ? newSeverity : severity;
        return new Alert(id, venueId, zoneId, zoneName, higher, newOccupancy, capacity, status, notificationStatus,
                openedAt, acknowledgedBy, acknowledgedAt, resolvedAt);
    }

    /** Saga step: the notification service answered. */
    public Alert withNotification(NotificationStatus outcome) {
        return new Alert(id, venueId, zoneId, zoneName, severity, occupancy, capacity, status, outcome, openedAt,
                acknowledgedBy, acknowledgedAt, resolvedAt);
    }
}
