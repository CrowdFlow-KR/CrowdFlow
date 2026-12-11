package ec.edu.uce.crowdflow.alert;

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
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Functional test: the whole service over HTTP with a real Kafka and DynamoDB Local (Testcontainers),
 * a fake venue service and a JWKS endpoint, so token checks and the venue call run as in production.
 * Covers the alert saga: alert.created goes out, notification.failed comes back and compensates.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "crowdflow.dynamodb.create-tables=true")
class AlertApiIT {

    private static final UUID VENUE = UUID.randomUUID();
    private static final UUID ZONE = UUID.randomUUID();

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    @Container
    static GenericContainer<?> dynamodb = new GenericContainer<>("amazon/dynamodb-local:2.5.3").withExposedPorts(8000);

    private static final RSAKey SIGNING_KEY = generateKey();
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
        registry.add("crowdflow.venue.base-url", () -> fakes);
        registry.add("crowdflow.dynamodb.endpoint",
                () -> "http://" + dynamodb.getHost() + ":" + dynamodb.getMappedPort(8000));
    }

    @AfterAll
    static void stopFakes() {
        FAKES.stop(0);
    }

    @Test
    void anOvercrowdedZoneOpensAnAlertPublishesItAndCompensatesAFailedNotification() throws Exception {
        try (KafkaConsumer<String, String> consumer = consumer()) {
            consumer.subscribe(List.of("alert.created"));

            ResponseEntity<JsonNode> calm = report(50);
            assertThat(calm.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

            ResponseEntity<JsonNode> created = report(85);
            assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            String alertId = created.getBody().get("id").asText();
            assertThat(created.getBody().get("severity").asText()).isEqualTo("WARNING");
            assertThat(created.getBody().get("notificationStatus").asText()).isEqualTo("PENDING");

            JsonNode event = awaitEvent(consumer, alertId);
            assertThat(event.get("zoneName").asText()).isEqualTo("Stage");
            assertThat(event.get("occupancy").asInt()).isEqualTo(85);

            ResponseEntity<JsonNode> worse = report(120);
            assertThat(worse.getBody().get("id").asText()).isEqualTo(alertId);
            assertThat(worse.getBody().get("severity").asText()).isEqualTo("CRITICAL");

            kafkaTemplate.send("notification.failed", VENUE.toString(),
                    json.writeValueAsString(Map.of("alertId", alertId, "reason", "n8n unreachable"))).get();
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                    assertThat(get("/api/alerts/" + alertId).getBody().get("notificationStatus").asText())
                            .isEqualTo("FAILED"));

            ResponseEntity<JsonNode> list = get("/api/alerts?venueId=" + VENUE);
            assertThat(list.getBody()).hasSize(1);
            assertThat(http.exchange("/api/alerts/" + alertId + "/resolve", HttpMethod.POST,
                    new HttpEntity<>(bearer()), JsonNode.class).getBody().get("status").asText()).isEqualTo("RESOLVED");
            assertThat(get("/api/alerts?venueId=" + VENUE).getBody()).isEmpty();
        }
    }

    @Test
    void anUnknownZoneIsNotFoundAndNoTokenIsUnauthorized() {
        Map<String, Object> body = Map.of("venueId", VENUE, "zoneId", UUID.randomUUID(), "occupancy", 90);
        assertThat(http.exchange("/api/alerts/occupancy", HttpMethod.POST, new HttpEntity<>(body, bearer()), JsonNode.class)
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(http.exchange("/api/alerts/occupancy", HttpMethod.POST, new HttpEntity<>(body), JsonNode.class)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private ResponseEntity<JsonNode> report(int occupancy) {
        Map<String, Object> body = Map.of("venueId", VENUE, "zoneId", ZONE, "occupancy", occupancy);
        return http.exchange("/api/alerts/occupancy", HttpMethod.POST, new HttpEntity<>(body, bearer()), JsonNode.class);
    }

    private ResponseEntity<JsonNode> get(String path) {
        return http.exchange(path, HttpMethod.GET, new HttpEntity<>(bearer()), JsonNode.class);
    }

    private JsonNode awaitEvent(KafkaConsumer<String, String> consumer, String alertId) throws Exception {
        List<JsonNode> seen = new ArrayList<>();
        await().atMost(Duration.ofSeconds(30)).until(() -> {
            for (ConsumerRecord<String, String> record : KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(1))) {
                seen.add(json.readTree(record.value()));
            }
            return seen.stream().anyMatch(e -> e.get("alertId").asText().equals(alertId));
        });
        return seen.stream().filter(e -> e.get("alertId").asText().equals(alertId)).findFirst().orElseThrow();
    }

    private static KafkaConsumer<String, String> consumer() {
        Map<String, Object> props = KafkaTestUtils.consumerProps(kafka.getBootstrapServers(), "it-" + UUID.randomUUID(), "true");
        props.put("auto.offset.reset", "earliest");
        return new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer());
    }

    private static HttpHeaders bearer() {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("crowdflow-auth")
                .audience(List.of("crowdflow"))
                .subject(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("email", "operator@crowdflow.test")
                .claim("roles", List.of("EMERGENCY_OPERATOR"))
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

    /** JWKS like the auth service, and GET /api/venues/{venueId}/zones/{zoneId} like the venue service. */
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
            server.createContext("/api/venues/", exchange -> {
                boolean known = exchange.getRequestURI().getPath().endsWith("/zones/" + ZONE)
                        && exchange.getRequestHeaders().getFirst("Authorization") != null;
                byte[] zone = ("{\"id\":\"" + ZONE + "\",\"venueId\":\"" + VENUE
                        + "\",\"name\":\"Stage\",\"capacity\":100,\"alertOccupancy\":80}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                if (known) {
                    exchange.sendResponseHeaders(200, zone.length);
                    exchange.getResponseBody().write(zone);
                } else {
                    exchange.sendResponseHeaders(404, -1);
                }
                exchange.close();
            });
            server.start();
            return server;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
