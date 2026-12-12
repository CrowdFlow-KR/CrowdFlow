package ec.edu.uce.crowdflow.venue.adapter.out.persistence;

import ec.edu.uce.crowdflow.venue.adapter.out.persistence.VenueEntities.ConnectionEntity;
import ec.edu.uce.crowdflow.venue.adapter.out.persistence.VenueEntities.ExitEntity;
import ec.edu.uce.crowdflow.venue.adapter.out.persistence.VenueEntities.VenueEntity;
import ec.edu.uce.crowdflow.venue.adapter.out.persistence.VenueEntities.ZoneEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

final class VenueJpaRepositories {

    private VenueJpaRepositories() {
    }

    interface Venues extends JpaRepository<VenueEntity, UUID> {
        List<VenueEntity> findAllByOrderByNameAsc();
    }

    interface Zones extends JpaRepository<ZoneEntity, UUID> {
        List<ZoneEntity> findByVenueIdOrderByNameAsc(UUID venueId);

        void deleteByVenueId(UUID venueId);
    }

    interface Exits extends JpaRepository<ExitEntity, UUID> {
        List<ExitEntity> findByVenueIdOrderByNameAsc(UUID venueId);

        void deleteByVenueId(UUID venueId);
    }

    interface Connections extends JpaRepository<ConnectionEntity, UUID> {
        List<ConnectionEntity> findByVenueId(UUID venueId);

        void deleteByVenueId(UUID venueId);
    }
}
