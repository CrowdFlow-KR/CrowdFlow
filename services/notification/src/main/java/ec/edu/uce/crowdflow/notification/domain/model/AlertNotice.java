package ec.edu.uce.crowdflow.notification.domain.model;

import java.util.Objects;
import java.util.UUID;

/** What arrives with alert.created: enough to write the message without calling the alert service. */
public record AlertNotice(UUID alertId, UUID venueId, String zoneName, String severity, String message) {

    public AlertNotice {
        Objects.requireNonNull(alertId, "alertId");
        Objects.requireNonNull(venueId, "venueId");
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(message, "message");
    }

    public String title() {
        return "[" + severity + "] CrowdFlow alert in " + zoneName;
    }
}
