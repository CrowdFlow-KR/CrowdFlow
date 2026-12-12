package ec.edu.uce.crowdflow.alert.application.port.in;

import java.util.UUID;

/** Saga replies from the notification service. */
public interface NotificationOutcomeUseCase {

    void notificationSent(UUID alertId);

    /** Compensation: the alert is flagged so the operator calls the venue by hand. */
    void notificationFailed(UUID alertId, String reason);
}
