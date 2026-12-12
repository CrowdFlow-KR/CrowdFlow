package ec.edu.uce.crowdflow.notification.adapter.out.n8n;

import ec.edu.uce.crowdflow.notification.application.port.out.Messenger;
import ec.edu.uce.crowdflow.notification.application.service.MessengerException;
import ec.edu.uce.crowdflow.notification.domain.model.AlertNotice;
import ec.edu.uce.crowdflow.notification.domain.model.Channel;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.springframework.web.client.RestClient;

/**
 * Hands the message to the n8n workflow WF1 alert-dispatch (POST to its webhook), which sends the
 * email. Resilience (ADR-14): 3 s timeout on the HTTP client, 3 attempts, and a circuit breaker that
 * fails fast while n8n is down, so the Kafka consumer is not stuck on timeouts.
 */
public class N8nMessenger implements Messenger {

    private final RestClient n8n;
    private final String webhookPath;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;

    public N8nMessenger(RestClient n8n, String webhookPath, CircuitBreaker circuitBreaker, Retry retry) {
        this.n8n = n8n;
        this.webhookPath = webhookPath;
        this.circuitBreaker = circuitBreaker;
        this.retry = retry;
    }

    @Override
    public int send(AlertNotice notice, List<Channel> channels) {
        Map<String, Object> body = Map.of(
                "alertId", notice.alertId(),
                "venueId", notice.venueId(),
                "title", notice.title(),
                "body", notice.message(),
                "severity", notice.severity(),
                "channels", channels.stream()
                        .map(channel -> Map.of("type", channel.type().name(), "target", channel.target()))
                        .toList());
        AtomicInteger attempts = new AtomicInteger();
        Supplier<Void> call = () -> {
            attempts.incrementAndGet();
            n8n.post().uri(webhookPath).body(body).retrieve().toBodilessEntity();
            return null;
        };
        try {
            Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(circuitBreaker, call)).get();
            return attempts.get();
        } catch (RuntimeException e) {
            throw new MessengerException("n8n did not accept the notification: " + e.getMessage(), attempts.get(), e);
        }
    }
}
