package ec.edu.uce.crowdflow.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Functional test of the saga step: alert.created from Kafka, channels in a real PostgreSQL, a fake
 * n8n webhook, and the reply on notification.sent or notification.failed.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NotificationApiIT {

    private static final UUID VENUE = UUID.randomUUID();

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.4-alpine");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    private static final RSAKey SIGNING_KEY = generateKey();
    private static final List<String> N8N_CALLS = new CopyOnWriteArrayList<>();
    private static volatile boolean n8nDown;
    private static final HttpServer FAKES = startFakes();

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ObjectMapper json;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        String fakes = "http://localhost:" + FAKES.getAddress().getPort();
        registry.add("crowdflow.security.jwks-uri", () -> fakes + "/.well-known/jwks.json");
        registry.add("crowdflow.n8n.base-url", () -> fakes);
        registry.add("resilience4j.retry.instances.n8n.wait-duration", () -> "50ms");
    }

    @AfterAll
    static void stopFakes() {
        FAKES.stop(0);
    }

    @Test
    void anAlertIsSentThroughN8nAndTheSagaAnswersSentThenFailedWhenN8nIsDown() throws Exception {
        ResponseEntity<JsonNode> channel = http.exchange("/api/notifications/channels", HttpMethod.POST,
                new HttpEntity<>(Map.of("venueId", VENUE, "type", "EMAIL", "target", "chief@venue.ec"), bearer("VENUE_ADMIN")),
                JsonNode.class);
        assertThat(channel.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        try (KafkaConsumer<String, String> consumer = consumer()) {
            consumer.subscribe(List.of("notification.sent", "notification.failed"));

            UUID delivered = UUID.randomUUID();
            publishAlert(delivered);
            assertThat(awaitReply(consumer, delivered).topic()).isEqualTo("notification.sent");
            assertThat(N8N_CALLS).anyMatch(body -> body.contains(delivered.toString()) && body.contains("chief@venue.ec"));

            publishAlert(delivered); // duplicate: no second email, no second reply
            n8nDown = true;
            UUID lost = UUID.randomUUID();
            publishAlert(lost);
            ConsumerRecord<String, String> failed = awaitReply(consumer, lost);
            assertThat(failed.topic()).isEqualTo("notification.failed");
            assertThat(json.readTree(failed.value()).get("reason").asText()).contains("n8n");
        }

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            JsonNode log = http.exchange("/api/notifications/deliveries?venueId=" + VENUE, HttpMethod.GET,
                    new HttpEntity<>(bearer("EMERGENCY_OPERATOR")), JsonNode.class).getBody();
            assertThat(log).hasSize(2);
            assertThat(log.findValuesAsText("status")).containsExactlyInAnyOrder("SENT", "FAILED");
        });
        assertThat(N8N_CALLS.stream().filter(body -> body.contains("chief@venue.ec")).count()).isEqualTo(1 + 3);
    }

    private void publishAlert(UUID alertId) throws Exception {
        Map<String, Object> event = Map.of("eventId", UUID.randomUUID(), "alertId", alertId, "venueId", VENUE,
                "zoneName", "Stage", "severity", "WARNING", "message", "Zone Stage has 85 of 100 people (WARNING)");
        kafkaTemplate.send("alert.created", VENUE.toString(), json.writeValueAsString(event)).get();
    }

    private ConsumerRecord<String, String> awaitReply(KafkaConsumer<String, String> consumer, UUID alertId) {
        List<ConsumerRecord<String, String>> seen = new ArrayList<>();
        await().atMost(Duration.ofSeconds(40)).until(() -> {
            KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(1)).forEach(seen::add);
            return seen.stream().anyMatch(r -> r.key().equals(alertId.toString()));
        });
        return seen.stream().filter(r -> r.key().equals(alertId.toString())).findFirst().orElseThrow();
    }

    private static KafkaConsumer<String, String> consumer() {
        Map<String, Object> props = KafkaTestUtils.consumerProps(kafka.getBootstrapServers(), "it-" + UUID.randomUUID(), "true");
        props.put("auto.offset.reset", "earliest");
        return new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer());
    }

    private static HttpHeaders bearer(String role) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("crowdflow-auth")
                .subject(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("roles", List.of(role))
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(SIGNING_KEY.getKeyID()).build();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(SIGNING_KEY)))
                .encode(JwtEncoderParameters.from(header, claims)).getTokenValue());
        return headers;
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test-key").keyUse(KeyUse.SIGNATURE).generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** JWKS like the auth service, and the n8n WF1 webhook (answers 500 while n8nDown is set). */
    private static HttpServer startFakes() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            byte[] jwks = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/.well-known/jwks.json", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, jwks.length);
                exchange.getResponseBody().write(jwks);
                exchange.close();
            });
            server.createContext("/webhook/alert-dispatch", exchange -> {
                N8N_CALLS.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                exchange.sendResponseHeaders(n8nDown ? 500 : 200, -1);
                exchange.close();
            });
            server.start();
            return server;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
