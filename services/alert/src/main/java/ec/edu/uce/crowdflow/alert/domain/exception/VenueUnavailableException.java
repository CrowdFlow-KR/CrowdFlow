package ec.edu.uce.crowdflow.alert.domain.exception;

/** The venue service did not answer and there is no cached copy of the zone to fall back on. */
public class VenueUnavailableException extends RuntimeException {

    public VenueUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
