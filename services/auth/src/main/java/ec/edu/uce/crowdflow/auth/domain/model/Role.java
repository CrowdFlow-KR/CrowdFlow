package ec.edu.uce.crowdflow.auth.domain.model;

/** Roles defined in the CrowdFlow requirements (RF-04, use case diagram). */
public enum Role {
    /** Manages users and roles, and can configure any venue. */
    SUPER_ADMIN,
    /** Configures venues, zones, exits, cameras and thresholds; sees analytics and reports. */
    VENUE_ADMIN,
    /** Watches the live heat map, handles alerts and triggers emergency mode. */
    EMERGENCY_OPERATOR
}
