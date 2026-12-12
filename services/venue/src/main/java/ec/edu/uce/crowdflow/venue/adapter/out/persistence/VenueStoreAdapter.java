package ec.edu.uce.crowdflow.venue.adapter.out.persistence;

import ec.edu.uce.crowdflow.venue.adapter.out.persistence.VenueEntities.ConnectionEntity;
import ec.edu.uce.crowdflow.venue.adapter.out.persistence.VenueEntities.ExitEntity;
import ec.edu.uce.crowdflow.venue.adapter.out.persistence.VenueEntities.VenueEntity;
import ec.edu.uce.crowdflow.venue.adapter.out.persistence.VenueEntities.ZoneEntity;
import ec.edu.uce.crowdflow.venue.application.port.out.VenueStore;
import ec.edu.uce.crowdflow.venue.domain.model.Connection;
import ec.edu.uce.crowdflow.venue.domain.model.Exit;
import ec.edu.uce.crowdflow.venue.domain.model.Venue;
import ec.edu.uce.crowdflow.venue.domain.model.Zone;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class VenueStoreAdapter implements VenueStore {

    private final VenueJpaRepositories.Venues venues;
    private final VenueJpaRepositories.Zones zones;
    private final VenueJpaRepositories.Exits exits;
    private final VenueJpaRepositories.Connections connections;

    VenueStoreAdapter(VenueJpaRepositories.Venues venues, VenueJpaRepositories.Zones zones,
            VenueJpaRepositories.Exits exits, VenueJpaRepositories.Connections connections) {
        this.venues = venues;
        this.zones = zones;
        this.exits = exits;
        this.connections = connections;
    }

    @Override
    public Venue save(Venue v) {
        return toDomain(venues.save(new VenueEntity(v.id(), v.name(), v.address(), v.capacity(), v.createdAt())));
    }

    @Override
    public Optional<Venue> findVenue(UUID venueId) {
        return venues.findById(venueId).map(VenueStoreAdapter::toDomain);
    }

    @Override
    public List<Venue> findAllVenues() {
        return venues.findAllByOrderByNameAsc().stream().map(VenueStoreAdapter::toDomain).toList();
    }

    @Override
    public void deleteVenue(UUID venueId) {
        // Children first: connections and exits point to zones, zones point to the venue.
        connections.deleteByVenueId(venueId);
        exits.deleteByVenueId(venueId);
        zones.deleteByVenueId(venueId);
        venues.deleteById(venueId);
    }

    @Override
    public Zone save(Zone z) {
        return toDomain(zones.save(new ZoneEntity(z.id(), z.venueId(), z.name(), z.capacity(), z.areaSquareMeters(),
                z.alertThresholdPercent())));
    }

    @Override
    public List<Zone> findZones(UUID venueId) {
        return zones.findByVenueIdOrderByNameAsc(venueId).stream().map(VenueStoreAdapter::toDomain).toList();
    }

    @Override
    public Exit save(Exit e) {
        return toDomain(exits.save(new ExitEntity(e.id(), e.venueId(), e.zoneId(), e.name(), e.capacityPerMinute())));
    }

    @Override
    public List<Exit> findExits(UUID venueId) {
        return exits.findByVenueIdOrderByNameAsc(venueId).stream().map(VenueStoreAdapter::toDomain).toList();
    }

    @Override
    public Connection save(Connection c) {
        return toDomain(connections.save(new ConnectionEntity(c.id(), c.venueId(), c.fromZoneId(), c.toZoneId(),
                c.distanceMeters(), c.widthMeters())));
    }

    @Override
    public List<Connection> findConnections(UUID venueId) {
        return connections.findByVenueId(venueId).stream().map(VenueStoreAdapter::toDomain).toList();
    }

    private static Venue toDomain(VenueEntity e) {
        return new Venue(e.id, e.name, e.address, e.capacity, e.createdAt);
    }

    private static Zone toDomain(ZoneEntity e) {
        return new Zone(e.id, e.venueId, e.name, e.capacity, e.areaSquareMeters, e.alertThresholdPercent);
    }

    private static Exit toDomain(ExitEntity e) {
        return new Exit(e.id, e.venueId, e.zoneId, e.name, e.capacityPerMinute);
    }

    private static Connection toDomain(ConnectionEntity e) {
        return new Connection(e.id, e.venueId, e.fromZoneId, e.toZoneId, e.distanceMeters, e.widthMeters);
    }
}
