package ec.edu.uce.crowdflow.notification.domain.model;

/** RECEIVED while it is being sent; SENT or FAILED once the saga step is over. */
public enum DeliveryStatus {
    RECEIVED,
    SENT,
    FAILED
}
