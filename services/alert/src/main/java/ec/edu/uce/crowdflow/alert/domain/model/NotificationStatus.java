package ec.edu.uce.crowdflow.alert.domain.model;

/**
 * State of the alert saga (alert, then notification). PENDING until the notification service answers;
 * FAILED is the compensation: the alert stays on the dashboard flagged for a manual call.
 */
public enum NotificationStatus {
    PENDING,
    SENT,
    FAILED
}
