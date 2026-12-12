package ec.edu.uce.crowdflow.notification.adapter.out.persistence;

import ec.edu.uce.crowdflow.notification.adapter.out.persistence.NotificationRepositories.ChannelRepository;
import ec.edu.uce.crowdflow.notification.adapter.out.persistence.NotificationRepositories.DeliveryRepository;
import ec.edu.uce.crowdflow.notification.application.port.out.ChannelStore;
import ec.edu.uce.crowdflow.notification.application.port.out.DeliveryStore;
import ec.edu.uce.crowdflow.notification.domain.model.Channel;
import ec.edu.uce.crowdflow.notification.domain.model.Delivery;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** PostgreSQL adapters for both outbound stores (RDS PostgreSQL in AWS). */
@Component
@Transactional
public class JpaStores implements ChannelStore, DeliveryStore {

    private final ChannelRepository channels;
    private final DeliveryRepository deliveries;

    JpaStores(ChannelRepository channels, DeliveryRepository deliveries) {
        this.channels = channels;
        this.deliveries = deliveries;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Channel> forVenue(UUID venueId) {
        return channels.forVenue(venueId).stream().map(ChannelEntity::toDomain).toList();
    }

    @Override
    public Channel save(Channel channel) {
        return channels.save(ChannelEntity.from(channel)).toDomain();
    }

    @Override
    public boolean delete(UUID channelId) {
        if (!channels.existsById(channelId)) {
            return false;
        }
        channels.deleteById(channelId);
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Delivery> find(UUID alertId) {
        return deliveries.findById(alertId).map(DeliveryEntity::toDomain);
    }

    @Override
    public Delivery save(Delivery delivery) {
        return deliveries.save(DeliveryEntity.from(delivery)).toDomain();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Delivery> byVenue(UUID venueId) {
        return deliveries.findByVenueId(venueId).stream().map(DeliveryEntity::toDomain).toList();
    }
}
