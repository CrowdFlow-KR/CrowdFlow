package ec.edu.uce.crowdflow.alert.adapter.out.venue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import ec.edu.uce.crowdflow.alert.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.alert.domain.exception.VenueUnavailableException;
import ec.edu.uce.crowdflow.alert.domain.model.ZoneCapacity;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** The venue call against a fake venue service: retry, circuit breaker, cached fallback and 404. */
class VenueZoneCatalogTest {

    private static final UUID VENUE = UUID.randomUUID();
    private static final UUID ZONE = UUID.randomUUID();

    private HttpServer server;
    private final AtomicInteger calls = new AtomicInteger();
    private volatile int status = 200;
    private CircuitBreaker breaker;
    private VenueZoneCatalog catalog;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/api/venues/", exchange -> {
            calls.incrementAndGet();
            byte[] body = ("{\"id\":\"" + ZONE + "\",\"venueId\":\"" + VENUE
                    + "\",\"name\":\"Stage\",\"capacity\":100,\"alertOccupancy\":80}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            if (status == 200) {
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            } else {
                exchange.sendResponseHeaders(status, -1);
            }
            exchange.close();
        });
        server.start();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(2));
        RestClient client = RestClient.builder().baseUrl("http://localhost:" + server.getAddress().getPort())
                .requestFactory(factory).build();
        breaker = CircuitBreaker.of("venue", CircuitBreakerConfig.custom()
                .slidingWindowSize(4).minimumNumberOfCalls(2).failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofMinutes(1))
                .ignoreExceptions(NotFoundException.class).build());
        Retry retry = Retry.of("venue", RetryConfig.custom().maxAttempts(3).waitDuration(Duration.ofMillis(10))
                .ignoreExceptions(NotFoundException.class).build());
        catalog = new VenueZoneCatalog(client, breaker, retry);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void readsTheZoneFromTheVenueService() {
        assertThat(catalog.zone(VENUE, ZONE)).isEqualTo(new ZoneCapacity(VENUE, ZONE, "Stage", 100, 80));
        assertThat(calls).hasValue(1);
    }

    @Test
    void retriesAndThenFallsBackToTheCachedZone() {
        catalog.zone(VENUE, ZONE);
        status = 500;
        calls.set(0);

        assertThat(catalog.zone(VENUE, ZONE).capacity()).isEqualTo(100);
        assertThat(calls).hasValue(3); // three attempts before the fallback
    }

    @Test
    void theBreakerOpensAndStopsCallingAFailingVenueService() {
        catalog.zone(VENUE, ZONE);
        status = 503;
        catalog.zone(VENUE, ZONE);
        catalog.zone(VENUE, ZONE);
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        calls.set(0);

        assertThat(catalog.zone(VENUE, ZONE).name()).isEqualTo("Stage");
        assertThat(calls).hasValue(0);
    }

    @Test
    void withoutACachedCopyTheVenueIsUnavailable() {
        status = 500;

        assertThatThrownBy(() -> catalog.zone(VENUE, ZONE)).isInstanceOf(VenueUnavailableException.class);
    }

    @Test
    void anUnknownZoneIsNotFoundAndNotRetried() {
        status = 404;

        assertThatThrownBy(() -> catalog.zone(VENUE, ZONE)).isInstanceOf(NotFoundException.class);
        assertThat(calls).hasValue(1);
        assertThat(breaker.getMetrics().getNumberOfFailedCalls()).isZero();
    }
}
