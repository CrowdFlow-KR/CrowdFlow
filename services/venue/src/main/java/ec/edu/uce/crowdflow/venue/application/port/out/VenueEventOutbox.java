package ec.edu.uce.crowdflow.venue.application.port.out;

import ec.edu.uce.crowdflow.venue.domain.event.VenueChangedEvent;

/**
 * Transactional Outbox: the event is stored in the same database transaction as the change.
 * A separate relay publishes it to Kafka, so a change is never saved without its event (or vice versa).
 */
public interface VenueEventOutbox {

    void append(VenueChangedEvent event);
}
