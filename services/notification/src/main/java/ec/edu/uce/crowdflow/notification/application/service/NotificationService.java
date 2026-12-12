package ec.edu.uce.crowdflow.notification.application.service;

import ec.edu.uce.crowdflow.notification.application.port.in.ChannelsUseCase;
import ec.edu.uce.crowdflow.notification.application.port.in.HandleAlertUseCase;
import ec.edu.uce.crowdflow.notification.application.port.out.ChannelStore;
import ec.edu.uce.crowdflow.notification.application.port.out.DeliveryStore;
import ec.edu.uce.crowdflow.notification.application.port.out.Messenger;
import ec.edu.uce.crowdflow.notification.application.port.out.SagaReplies;
import ec.edu.uce.crowdflow.notification.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.notification.domain.model.AlertNotice;
import ec.edu.uce.crowdflow.notification.domain.model.Channel;
import ec.edu.uce.crowdflow.notification.domain.model.ChannelType;
import ec.edu.uce.crowdflow.notification.domain.model.Delivery;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Notification side of the alert saga (choreography, ADR-15). For every alert.created it sends the
 * message through n8n and answers with notification.sent, or with notification.failed when there is
 * no channel or n8n stays down after the retries; the alert service then runs its compensation.
 */
public class NotificationService implements HandleAlertUseCase, ChannelsUseCase {

    private final ChannelStore channels;
    private final DeliveryStore deliveries;
    private final Messenger messenger;
    private final SagaReplies replies;
    private final Clock clock;

    public NotificationService(ChannelStore channels, DeliveryStore deliveries, Messenger messenger, SagaReplies replies,
            Clock clock) {
        this.channels = channels;
        this.deliveries = deliveries;
        this.messenger = messenger;
        this.replies = replies;
        this.clock = clock;
    }

    @Override
    public Delivery handle(AlertNotice notice) {
        Delivery delivery = deliveries.find(notice.alertId())
                .orElseGet(() -> deliveries.save(Delivery.received(notice, clock.instant())));
        if (delivery.isDone()) {
            return delivery; // duplicate event: the saga step already ran
        }
        List<Channel> targets = channels.forVenue(notice.venueId());
        if (targets.isEmpty()) {
            return fail(delivery, "No notification channel configured for the venue", 0);
        }
        int attempts;
        try {
            attempts = messenger.send(notice, targets);
        } catch (MessengerException e) {
            return fail(delivery, e.getMessage(), e.attempts());
        }
        Delivery sent = deliveries.save(delivery.sent(targets.size(), attempts, clock.instant()));
        replies.sent(notice.alertId(), targets.size());
        return sent;
    }

    private Delivery fail(Delivery delivery, String reason, int attempts) {
        Delivery failed = deliveries.save(delivery.failed(reason, attempts, clock.instant()));
        replies.failed(delivery.alertId(), failed.lastError());
        return failed;
    }

    @Override
    public List<Channel> channels(UUID venueId) {
        return channels.forVenue(venueId);
    }

    @Override
    public Channel addChannel(UUID venueId, ChannelType type, String target) {
        return channels.save(Channel.create(venueId, type, target, clock.instant()));
    }

    @Override
    public void removeChannel(UUID channelId) {
        if (!channels.delete(channelId)) {
            throw new NotFoundException("Channel " + channelId + " not found");
        }
    }

    @Override
    public List<Delivery> deliveries(UUID venueId) {
        return deliveries.byVenue(venueId).stream()
                .sorted(Comparator.comparing(Delivery::receivedAt).reversed())
                .toList();
    }
}
