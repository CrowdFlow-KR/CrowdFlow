package ec.edu.uce.crowdflow.auth.adapter.out.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.uce.crowdflow.auth.application.port.out.UserEventPublisher;
import java.time.Clock;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Chooses the {@link UserEventPublisher}: Kafka when {@code crowdflow.events.enabled} is true (docker
 * compose, QA, Prod), otherwise one that only logs (tests and running auth on its own).
 */
@Configuration
class UserEventsConfig {

    private static final Logger log = LoggerFactory.getLogger(UserEventsConfig.class);

    @Configuration
    @ConditionalOnProperty(name = "crowdflow.events.enabled", havingValue = "true")
    static class Kafka {

        @Bean
        UserEventPublisher kafkaUserEventPublisher(KafkaTemplate<String, String> kafka, ObjectMapper json,
                Clock clock, @Value("${crowdflow.topics.user-created}") String topic) {
            return new KafkaUserEventPublisher(kafka, json, clock, topic);
        }

        /** Created on startup if missing, like venue.changed. */
        @Bean
        NewTopic userCreatedTopic(@Value("${crowdflow.topics.user-created}") String name) {
            return TopicBuilder.name(name).partitions(3).replicas(1).build();
        }
    }

    @Bean
    @ConditionalOnProperty(name = "crowdflow.events.enabled", havingValue = "false", matchIfMissing = true)
    UserEventPublisher loggingUserEventPublisher() {
        return user -> log.debug("Events disabled: user.created for {} not published", user.id());
    }
}
