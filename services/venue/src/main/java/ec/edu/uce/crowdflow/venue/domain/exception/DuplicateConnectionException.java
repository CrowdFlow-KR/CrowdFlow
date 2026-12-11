package ec.edu.uce.crowdflow.venue.domain.exception;

import java.util.UUID;

public class DuplicateConnectionException extends RuntimeException {

    public DuplicateConnectionException(UUID zoneA, UUID zoneB) {
        super("Zones " + zoneA + " and " + zoneB + " are already connected");
    }
}
