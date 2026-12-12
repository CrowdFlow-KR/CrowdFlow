package ec.edu.uce.crowdflow.alert.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.uce.crowdflow.alert.adapter.in.messaging.NotificationOutcomeListener;
import ec.edu.uce.crowdflow.alert.adapter.out.dynamodb.DynamoAlertStore;
import ec.edu.uce.crowdflow.alert.adapter.out.messaging.KafkaAlertEvents;
import ec.edu.uce.crowdflow.alert.adapter.out.venue.VenueZoneCatalog;
import ec.edu.uce.crowdflow.alert.application.service.AlertService;
import ec.edu.uce.crowdflow.alert.domain.policy.ThresholdSeverityPolicy;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.client.RestClient;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClientBuilder;

/** Wires the hexagon: the application service gets its adapters here, and only here. */
@Configuration
class AppConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** ECS task role (LabRole) in AWS; DynamoDB Local with a static dummy key locally and in tests. */
    @Bean(destroyMethod = "close")
    DynamoDbClient dynamoDbClient(@Value("${crowdflow.dynamodb.region}") String region,
            @Value("${crowdflow.dynamodb.endpoint:}") String endpoint) {
        DynamoDbClientBuilder builder = DynamoDbClient.builder().region(Region.of(region));
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint))
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local")));
        }
        return builder.build();
    }

    /** 1 s to connect and 2 s to answer: the timeout part of the venue call (ADR-14). */
    @Bean
    RestClient venueRestClient(@Value("${crowdflow.venue.base-url}") String baseUrl,
            @Value("${crowdflow.venue.timeout}") Duration timeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(1));
        factory.setReadTimeout(timeout);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Bean
    VenueZoneCatalog venueZoneCatalog(RestClient venueRestClient, CircuitBreakerRegistry circuitBreakers,
            RetryRegistry retries) {
        return new VenueZoneCatalog(venueRestClient, circuitBreakers.circuitBreaker("venue"), retries.retry("venue"));
    }

    @Bean
    AlertService alertService(DynamoDbClient dynamo, VenueZoneCatalog zones, KafkaTemplate<String, String> kafka,
            ObjectMapper json, Clock clock,
            @Value("${crowdflow.dynamodb.alerts-table}") String table,
            @Value("${crowdflow.dynamodb.create-tables:false}") boolean createTables,
            @Value("${crowdflow.topics.alert-created}") String alertCreated) {
        if (createTables) {
            DynamoAlertStore.createTableIfMissing(dynamo, table);
        }
        return new AlertService(new DynamoAlertStore(dynamo, table), zones, new KafkaAlertEvents(kafka, json, alertCreated),
                new ThresholdSeverityPolicy(), clock);
    }

    @Bean
    NotificationOutcomeListener notificationOutcomeListener(AlertService service, ObjectMapper json) {
        return new NotificationOutcomeListener(service, json);
    }

    /**
     * Created on startup if missing (local and QA). The saga topics alert reads are declared here too, with
     * the same partitions as in notification: a listener that starts first would otherwise get a topic
     * auto-created with 1 partition, and miss the partitions added later until its metadata refreshes.
     */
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
                .info(new Info().title("CrowdFlow alert service").version("0.1.0")
                        .description("Zone occupancy alerts (RF-27). New alerts are published on alert.created"))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
