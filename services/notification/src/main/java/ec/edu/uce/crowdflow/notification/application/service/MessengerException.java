package ec.edu.uce.crowdflow.notification.application.service;

/** The messenger gave up (retries spent or circuit open). attempts = calls actually made to n8n. */
public class MessengerException extends RuntimeException {

    private final int attempts;

    public MessengerException(String message, int attempts, Throwable cause) {
        super(message, cause);
        this.attempts = attempts;
    }

    public int attempts() {
        return attempts;
    }
}
