package ec.edu.uce.crowdflow.notification.adapter.out.n8n;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import ec.edu.uce.crowdflow.notification.application.service.MessengerException;
import ec.edu.uce.crowdflow.notification.domain.model.AlertNotice;
import ec.edu.uce.crowdflow.notification.domain.model.Channel;
import ec.edu.uce.crowdflow.notification.domain.model.ChannelType;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** The n8n call against a fake webhook: success, retry, open circuit. */
class N8nMessengerTest {

    private static final AlertNotice NOTICE = new AlertNotice(UUID.randomUUID(), UUID.randomUUID(), "Stage", "CRITICAL",
            "Zone Stage has 120 of 100 people (CRITICAL)");
    private static final List<Channel> CHANNELS = List.of(
            Channel.create(null, ChannelType.EMAIL, "chief@venue.ec", Instant.now()));

    private HttpServer server;
    private final AtomicInteger hits = new AtomicInteger();
    private volatile int failuresLeft;
    private CircuitBreaker breaker;
    private N8nMessenger messenger;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/webhook/alert-dispatch", exchange -> {
            hits.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            int status = failuresLeft-- > 0 ? 500 : 200;
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        breaker = CircuitBreaker.of("n8n", CircuitBreakerConfig.custom().slidingWindowSize(4).minimumNumberOfCalls(4)
                .failureRateThreshold(50).waitDurationInOpenState(Duration.ofMinutes(1)).build());
        Retry retry = Retry.of("n8n", RetryConfig.custom().maxAttempts(3).waitDuration(Duration.ofMillis(10))
                .ignoreExceptions(CallNotPermittedException.class).build());
        messenger = new N8nMessenger(RestClient.create("http://localhost:" + server.getAddress().getPort()),
                "/webhook/alert-dispatch", breaker, retry);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void oneCallWhenN8nAnswers() {
        assertThat(messenger.send(NOTICE, CHANNELS)).isEqualTo(1);
        assertThat(hits).hasValue(1);
    }

    @Test
    void aShortGlitchIsRetried() {
        failuresLeft = 2;

        assertThat(messenger.send(NOTICE, CHANNELS)).isEqualTo(3);
    }

    @Test
    void whenN8nStaysDownItGivesUpAndThenTheBreakerFailsFast() {
        failuresLeft = Integer.MAX_VALUE;

        assertThatThrownBy(() -> messenger.send(NOTICE, CHANNELS)).isInstanceOf(MessengerException.class)
                .satisfies(e -> assertThat(((MessengerException) e).attempts()).isEqualTo(3));
        assertThatThrownBy(() -> messenger.send(NOTICE, CHANNELS)).isInstanceOf(MessengerException.class);
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        hits.set(0);

        assertThatThrownBy(() -> messenger.send(NOTICE, CHANNELS)).isInstanceOf(MessengerException.class)
                .satisfies(e -> assertThat(((MessengerException) e).attempts()).isZero());
        assertThat(hits).hasValue(0);
    }
}
