package ec.edu.uce.crowdflow.notification.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.uce.crowdflow.notification.adapter.in.messaging.AlertCreatedListener;
import ec.edu.uce.crowdflow.notification.adapter.out.messaging.KafkaSagaReplies;
import ec.edu.uce.crowdflow.notification.adapter.out.n8n.N8nMessenger;
import ec.edu.uce.crowdflow.notification.adapter.out.persistence.JpaStores;
import ec.edu.uce.crowdflow.notification.application.service.NotificationService;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.time.Clock;
import java.time.Duration;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.client.RestClient;

/** Wires the hexagon: the application service gets its adapters here, and only here. */
@Configuration
@EnableJpaRepositories(basePackages = "ec.edu.uce.crowdflow.notification.adapter.out.persistence",
        considerNestedRepositories = true)
class AppConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    N8nMessenger n8nMessenger(@Value("${crowdflow.n8n.base-url}") String baseUrl,
            @Value("${crowdflow.n8n.webhook-path}") String webhookPath,
            @Value("${crowdflow.n8n.timeout}") Duration timeout,
            CircuitBreakerRegistry circuitBreakers, RetryRegistry retries) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(1));
        factory.setReadTimeout(timeout);
        RestClient client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        return new N8nMessenger(client, webhookPath, circuitBreakers.circuitBreaker("n8n"), retries.retry("n8n"));
    }

    @Bean
    NotificationService notificationService(JpaStores stores, N8nMessenger messenger, KafkaTemplate<String, String> kafka,
            ObjectMapper json, Clock clock,
            @Value("${crowdflow.topics.notification-sent}") String sent,
            @Value("${crowdflow.topics.notification-failed}") String failed) {
        return new NotificationService(stores, stores, messenger, new KafkaSagaReplies(kafka, json, sent, failed), clock);
    }

    @Bean
    AlertCreatedListener alertCreatedListener(NotificationService service, ObjectMapper json) {
        return new AlertCreatedListener(service, json);
    }

    /** Declared on both sides of the saga with the same partitions (see alert's AppConfig). */
    @Bean
    NewTopic alertCreatedTopic(@Value("${crowdflow.topics.alert-created}") String name) {
        return TopicBuilder.name(name).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic notificationSentTopic(@Value("${crowdflow.topics.notification-sent}") String name) {
        return TopicBuilder.name(name).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic notificationFailedTopic(@Value("${crowdflow.topics.notification-failed}") String name) {
        return TopicBuilder.name(name).partitions(3).replicas(1).build();
    }

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info().title("CrowdFlow notification service").version("0.1.0")
                        .description("Notification channels and delivery log (RF-28); second step of the alert saga"))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
