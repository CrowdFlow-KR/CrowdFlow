package ec.edu.uce.crowdflow.notification.adapter.out.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

final class NotificationRepositories {

    private NotificationRepositories() {
    }

    interface ChannelRepository extends JpaRepository<ChannelEntity, UUID> {

        @Query("select c from ChannelEntity c where c.venueId = :venueId or c.venueId is null order by c.createdAt")
        List<ChannelEntity> forVenue(UUID venueId);
    }

    interface DeliveryRepository extends JpaRepository<DeliveryEntity, UUID> {

        List<DeliveryEntity> findByVenueId(UUID venueId);
    }
}
