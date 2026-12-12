package ec.edu.uce.crowdflow.alert.domain.model;

/** OPEN, then ACKNOWLEDGED by an operator, then RESOLVED. */
public enum AlertStatus {
    OPEN,
    ACKNOWLEDGED,
    RESOLVED
}
