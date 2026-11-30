package ec.edu.uce.crowdflow.auth.domain.model;

/** Roles defined in the CrowdFlow requirements. */
public enum Role {
    /** Manages venues, users and configuration. */
    ADMIN,
    /** Monitors venues, acknowledges alerts and triggers evacuations. */
    OPERATOR,
    /** Read-only access to dashboards and reports. */
    VIEWER
}
