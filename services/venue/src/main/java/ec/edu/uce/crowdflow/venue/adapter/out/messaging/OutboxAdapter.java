package ec.edu.uce.crowdflow.venue.adapter.out.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.uce.crowdflow.venue.application.port.out.VenueEventOutbox;
import ec.edu.uce.crowdflow.venue.domain.event.VenueChangedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Stores the event in the outbox table. MANDATORY: it must join the transaction of the change. */
@Component
class OutboxAdapter implements VenueEventOutbox {

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;

    OutboxAdapter(OutboxEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(VenueChangedEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            repository.save(new OutboxEventEntity(event.eventId(), event.venueId(), event.type().name(), payload,
                    event.occurredAt()));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize " + event.type(), e);
        }
    }
}
