package ec.edu.uce.crowdflow.venue.adapter.out.messaging;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publishes pending outbox events to Kafka in order and marks them as published.
 * Delivery is at-least-once: if the service stops between send and mark, the event is sent again,
 * which is why consumers deduplicate by eventId.
 */
@Component
class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int BATCH_SIZE = 100;

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafka;
    private final Clock clock;
    private final String topic;

    OutboxRelay(OutboxEventRepository repository, KafkaTemplate<String, String> kafka, Clock clock,
            @Value("${crowdflow.topics.venue-changed}") String topic) {
        this.repository = repository;
        this.kafka = kafka;
        this.clock = clock;
        this.topic = topic;
    }

    @Scheduled(fixedDelayString = "${crowdflow.outbox.poll-interval:PT2S}")
    @Transactional
    public void publishPending() {
        List<OutboxEventEntity> pending = repository.findByPublishedAtIsNullOrderByOccurredAtAsc(Limit.of(BATCH_SIZE));
        for (OutboxEventEntity event : pending) {
            try {
                kafka.send(topic, event.aggregateId.toString(), event.payload).get(5, TimeUnit.SECONDS);
                event.publishedAt = clock.instant();
            } catch (Exception e) {
                event.attempts++;
                log.warn("Outbox event {} not published yet (attempt {}): {}", event.id, event.attempts,
                        e.getMessage());
                // Stop here to keep per-venue ordering; the rest is retried on the next run.
                break;
            }
        }
    }
}
