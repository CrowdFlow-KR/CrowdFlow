package ec.edu.uce.crowdflow.notification.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationModelTest {

    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final AlertNotice NOTICE = new AlertNotice(UUID.randomUUID(), UUID.randomUUID(), "Stage", "WARNING",
            "Zone Stage has 85 of 100 people (WARNING)");

    @Test
    void channelsValidateTheirTarget() {
        assertThat(Channel.create(null, ChannelType.EMAIL, " chief@venue.ec ", NOW).target()).isEqualTo("chief@venue.ec");
        assertThat(Channel.create(null, ChannelType.TELEGRAM, "@crowdflow_ops", NOW).type()).isEqualTo(ChannelType.TELEGRAM);
        assertThatThrownBy(() -> Channel.create(null, ChannelType.EMAIL, "not-an-email", NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Channel.create(null, ChannelType.TELEGRAM, "abc", NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aDeliveryEndsSentOrFailed() {
        Delivery received = Delivery.received(NOTICE, NOW);
        assertThat(received.isDone()).isFalse();
        assertThat(received.title()).isEqualTo("[WARNING] CrowdFlow alert in Stage");

        Delivery sent = received.sent(2, 1, NOW);
        assertThat(sent.status()).isEqualTo(DeliveryStatus.SENT);
        assertThat(sent.channels()).isEqualTo(2);
        assertThat(sent.isDone()).isTrue();

        Delivery failed = received.failed("x".repeat(600), 3, NOW);
        assertThat(failed.status()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(failed.attempts()).isEqualTo(3);
        assertThat(failed.lastError()).hasSize(500);
        assertThat(received.failed(null, 0, NOW).lastError()).isEqualTo("unknown error");
    }
}
