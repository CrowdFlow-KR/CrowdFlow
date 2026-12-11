package ec.edu.uce.crowdflow.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.uce.crowdflow.notification.application.port.out.ChannelStore;
import ec.edu.uce.crowdflow.notification.application.port.out.DeliveryStore;
import ec.edu.uce.crowdflow.notification.application.port.out.Messenger;
import ec.edu.uce.crowdflow.notification.application.port.out.SagaReplies;
import ec.edu.uce.crowdflow.notification.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.notification.domain.model.AlertNotice;
import ec.edu.uce.crowdflow.notification.domain.model.Channel;
import ec.edu.uce.crowdflow.notification.domain.model.ChannelType;
import ec.edu.uce.crowdflow.notification.domain.model.Delivery;
import ec.edu.uce.crowdflow.notification.domain.model.DeliveryStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The notification step of the saga with in-memory adapters. */
class NotificationServiceTest {

    private static final UUID VENUE = UUID.randomUUID();

    private final Map<UUID, Channel> channelRows = new LinkedHashMap<>();
    private final Map<UUID, Delivery> deliveryRows = new LinkedHashMap<>();
    private final List<String> replies = new ArrayList<>();
    private int sends;
    private boolean n8nDown;

    private final ChannelStore channels = new ChannelStore() {
        @Override
        public List<Channel> forVenue(UUID venueId) {
            return channelRows.values().stream().filter(c -> c.venueId() == null || c.venueId().equals(venueId)).toList();
        }

        @Override
        public Channel save(Channel channel) {
            channelRows.put(channel.id(), channel);
            return channel;
        }

        @Override
        public boolean delete(UUID channelId) {
            return channelRows.remove(channelId) != null;
        }
    };

    private final DeliveryStore deliveries = new DeliveryStore() {
        @Override
        public Optional<Delivery> find(UUID alertId) {
            return Optional.ofNullable(deliveryRows.get(alertId));
        }

        @Override
        public Delivery save(Delivery delivery) {
            deliveryRows.put(delivery.alertId(), delivery);
            return delivery;
        }

        @Override
        public List<Delivery> byVenue(UUID venueId) {
            return deliveryRows.values().stream().filter(d -> d.venueId().equals(venueId)).toList();
        }
    };

    private final Messenger messenger = (notice, targets) -> {
        sends++;
        if (n8nDown) {
            throw new MessengerException("n8n down", 3, null);
        }
        return 1;
    };

    private final SagaReplies sagaReplies = new SagaReplies() {
        @Override
        public void sent(UUID alertId, int count) {
            replies.add("sent:" + alertId);
        }

        @Override
        public void failed(UUID alertId, String reason) {
            replies.add("failed:" + alertId + ":" + reason);
        }
    };

    private final NotificationService service = new NotificationService(channels, deliveries, messenger, sagaReplies,
            Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), ZoneOffset.UTC));

    private static AlertNotice notice() {
        return new AlertNotice(UUID.randomUUID(), VENUE, "Stage", "WARNING", "Zone Stage has 85 of 100 people (WARNING)");
    }

    @Test
    void anAlertIsSentThroughTheVenueChannelsAndTheSagaIsClosed() {
        service.addChannel(VENUE, ChannelType.EMAIL, "chief@venue.ec");
        service.addChannel(null, ChannelType.EMAIL, "security@crowdflow.ec");
        AlertNotice notice = notice();

        Delivery delivery = service.handle(notice);

        assertThat(delivery.status()).isEqualTo(DeliveryStatus.SENT);
        assertThat(delivery.channels()).isEqualTo(2);
        assertThat(replies).containsExactly("sent:" + notice.alertId());
    }

    @Test
    void aDuplicateEventIsNotSentTwice() {
        service.addChannel(VENUE, ChannelType.EMAIL, "chief@venue.ec");
        AlertNotice notice = notice();

        service.handle(notice);
        service.handle(notice);

        assertThat(sends).isEqualTo(1);
        assertThat(replies).hasSize(1);
    }

    @Test
    void withoutChannelsTheSagaFailsSoTheAlertCompensates() {
        AlertNotice notice = notice();

        Delivery delivery = service.handle(notice);

        assertThat(delivery.status()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(replies).singleElement().asString().startsWith("failed:" + notice.alertId());
        assertThat(sends).isZero();
    }

    @Test
    void whenN8nStaysDownTheSagaFails() {
        service.addChannel(VENUE, ChannelType.EMAIL, "chief@venue.ec");
        n8nDown = true;
        AlertNotice notice = notice();

        Delivery delivery = service.handle(notice);

        assertThat(delivery.status()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(delivery.attempts()).isEqualTo(3);
        assertThat(replies).containsExactly("failed:" + notice.alertId() + ":n8n down");
    }

    @Test
    void channelsAndDeliveriesCanBeManaged() {
        Channel channel = service.addChannel(VENUE, ChannelType.EMAIL, "chief@venue.ec");
        service.handle(notice());

        assertThat(service.channels(VENUE)).containsExactly(channel);
        assertThat(service.deliveries(VENUE)).hasSize(1);
        service.removeChannel(channel.id());
        assertThat(service.channels(VENUE)).isEmpty();
        assertThatThrownBy(() -> service.removeChannel(channel.id())).isInstanceOf(NotFoundException.class);
    }
}
