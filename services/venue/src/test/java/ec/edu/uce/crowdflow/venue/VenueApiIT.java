package ec.edu.uce.crowdflow.venue;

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
import org.springframework.jdbc.core.JdbcTemplate;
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
 * Functional test: the whole service over HTTP with a real PostgreSQL and a real Kafka (Testcontainers).
 * Tokens are signed here with a test RSA key whose public part is served as JWKS, the same way
 * the auth service does it, so token validation runs exactly as in production.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "crowdflow.outbox.poll-interval=PT0.2S")
class VenueApiIT {

    private static final String TOPIC = "venue.changed";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.4-alpine");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    private static final RSAKey SIGNING_KEY = generateKey();
    private static final HttpServer JWKS_SERVER = startJwksServer();

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @DynamicPropertySource
    static void authProperties(DynamicPropertyRegistry registry) {
        registry.add("crowdflow.auth.jwks-uri",
                () -> "http://localhost:" + JWKS_SERVER.getAddress().getPort() + "/.well-known/jwks.json");
    }

    @AfterAll
    static void stopJwksServer() {
        JWKS_SERVER.stop(0);
    }

    @Test
    void adminManagesVenueZonesAndExits() {
        UUID venueId = createVenue("Estadio Olimpico", 1_000);

        ResponseEntity<JsonNode> zone = post("/api/venues/" + venueId + "/zones",
                Map.of("name", "North stand", "capacity", 333, "alertThresholdPercent", 80), "ADMIN");
        assertThat(zone.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(zone.getBody().get("alertOccupancy").asInt()).isEqualTo(267);
        String zoneId = zone.getBody().get("id").asText();

        ResponseEntity<JsonNode> exit = post("/api/venues/" + venueId + "/exits",
                Map.of("zoneId", zoneId, "name", "Gate A", "widthCm", 180), "ADMIN");
        assertThat(exit.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        assertThat(get("/api/venues/" + venueId, "VIEWER").getBody().get("name").asText())
                .isEqualTo("Estadio Olimpico");
        assertThat(get("/api/venues/" + venueId + "/zones", "VIEWER").getBody()).hasSize(1);
        assertThat(get("/api/venues/" + venueId + "/zones/" + zoneId, "OPERATOR").getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(get("/api/venues/" + venueId + "/exits", "VIEWER").getBody().get(0).get("name").asText())
                .isEqualTo("Gate A");
    }

    @Test
    void zonesCannotExceedVenueCapacity() {
        UUID venueId = createVenue("Small hall", 100);
        post("/api/venues/" + venueId + "/zones", Map.of("name", "A", "capacity", 80, "alertThresholdPercent", 80),
                "ADMIN");

        ResponseEntity<JsonNode> tooBig = post("/api/venues/" + venueId + "/zones",
                Map.of("name", "B", "capacity", 30, "alertThresholdPercent", 80), "ADMIN");

        assertThat(tooBig.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(tooBig.getBody().get("detail").asText()).contains("110").contains("100");
    }

    @Test
    void viewerReadsButCannotWrite() {
        assertThat(get("/api/venues", "VIEWER").getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> denied = post("/api/venues", Map.of("name", "X", "capacity", 10), "VIEWER");

        assertThat(denied.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void requestsWithoutAValidTokenAre401() {
        assertThat(http.getForEntity("/api/venues", String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        HttpHeaders forged = new HttpHeaders();
        forged.setBearerAuth(tokenSignedBy(generateKey(), "ADMIN"));
        ResponseEntity<String> response = http.exchange("/api/venues", HttpMethod.GET, new HttpEntity<>(forged),
                String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void deletedVenueIsGone() {
        UUID venueId = createVenue("Temporary", 50);

        ResponseEntity<Void> deleted = http.exchange("/api/venues/" + venueId, HttpMethod.DELETE,
                new HttpEntity<>(bearer("ADMIN")), Void.class);

        assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(get("/api/venues/" + venueId, "VIEWER").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void changesArePublishedToKafkaThroughTheOutbox() throws Exception {
        UUID venueId = createVenue("Coliseo Rumiñahui", 500);
        String zoneId = post("/api/venues/" + venueId + "/zones",
                Map.of("name", "Court", "capacity", 200, "alertThresholdPercent", 90), "ADMIN")
                .getBody().get("id").asText();
        post("/api/venues/" + venueId + "/exits", Map.of("zoneId", zoneId, "name", "Gate 1", "widthCm", 200),
                "ADMIN");

        List<ConsumerRecord<String, String>> received = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(
                KafkaTestUtils.consumerProps(kafka.getBootstrapServers(), "it-" + UUID.randomUUID(), "false"),
                new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(TOPIC));
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(record -> {
                    if (venueId.toString().equals(record.key())) {
                        received.add(record);
                    }
                });
                return received.size() >= 3;
            });
        }

        List<JsonNode> events = new ArrayList<>();
        for (ConsumerRecord<String, String> record : received) {
            events.add(json.readTree(record.value()));
        }
        assertThat(events).extracting(event -> event.get("type").asText())
                .containsExactly("VENUE_CREATED", "ZONE_ADDED", "EXIT_ADDED");
        assertThat(events).allSatisfy(event -> {
            assertThat(event.get("venueId").asText()).isEqualTo(venueId.toString());
            assertThat(UUID.fromString(event.get("eventId").asText())).isNotNull();
        });
        assertThat(events.get(1).get("data").get("zoneId").asText()).isEqualTo(zoneId);

        await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.queryForObject(
                "SELECT count(*) FROM outbox_events WHERE published_at IS NULL", Integer.class) == 0);
    }

    // ----- helpers -----

    private UUID createVenue(String name, int capacity) {
        ResponseEntity<JsonNode> response = post("/api/venues", Map.of("name", name, "capacity", capacity), "ADMIN");
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(response.getBody().get("id").asText());
    }

    private ResponseEntity<JsonNode> post(String path, Map<String, Object> body, String role) {
        return http.postForEntity(path, new HttpEntity<>(body, bearer(role)), JsonNode.class);
    }

    private ResponseEntity<JsonNode> get(String path, String role) {
        return http.exchange(path, HttpMethod.GET, new HttpEntity<>(bearer(role)), JsonNode.class);
    }

    private static HttpHeaders bearer(String role) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(tokenSignedBy(SIGNING_KEY, role));
        return headers;
    }

    /** Same claims the auth service puts in its tokens. */
    private static String tokenSignedBy(RSAKey key, String role) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("crowdflow-auth")
                .audience(List.of("crowdflow"))
                .subject(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("email", role.toLowerCase() + "@crowdflow.test")
                .claim("roles", List.of(role))
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(key.getKeyID()).build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)))
                .encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test-key").keyUse(KeyUse.SIGNATURE).generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Serves the public key like GET /.well-known/jwks.json of the auth service. */
    private static HttpServer startJwksServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            byte[] body = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/.well-known/jwks.json", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
