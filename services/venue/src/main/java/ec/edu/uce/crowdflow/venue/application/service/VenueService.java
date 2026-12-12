package ec.edu.uce.crowdflow.venue.application.service;

import ec.edu.uce.crowdflow.venue.application.port.in.ManageVenuesUseCase;
import ec.edu.uce.crowdflow.venue.application.port.in.QueryVenuesUseCase;
import ec.edu.uce.crowdflow.venue.application.port.out.VenueEventOutbox;
import ec.edu.uce.crowdflow.venue.application.port.out.VenueStore;
import ec.edu.uce.crowdflow.venue.domain.event.VenueChangedEvent;
import ec.edu.uce.crowdflow.venue.domain.event.VenueChangedEvent.Type;
import ec.edu.uce.crowdflow.venue.domain.exception.CapacityExceededException;
import ec.edu.uce.crowdflow.venue.domain.exception.DuplicateConnectionException;
import ec.edu.uce.crowdflow.venue.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.venue.domain.model.Connection;
import ec.edu.uce.crowdflow.venue.domain.model.Exit;
import ec.edu.uce.crowdflow.venue.domain.model.RouteCheck;
import ec.edu.uce.crowdflow.venue.domain.model.Venue;
import ec.edu.uce.crowdflow.venue.domain.model.Zone;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VenueService implements ManageVenuesUseCase, QueryVenuesUseCase {

    private final VenueStore store;
    private final VenueEventOutbox outbox;
    private final Clock clock;

    public VenueService(VenueStore store, VenueEventOutbox outbox, Clock clock) {
        this.store = store;
        this.outbox = outbox;
        this.clock = clock;
    }

    // ----- commands (each one saves the change and its event atomically) -----

    @Override
    @Transactional
    public Venue createVenue(String name, String address, int capacity) {
        Venue venue = store.save(Venue.create(name, address, capacity, clock.instant()));
        publish(Type.VENUE_CREATED, venue.id(),
                Map.of("name", venue.name(), "capacity", venue.capacity()));
        return venue;
    }

    @Override
    @Transactional
    public void deleteVenue(UUID venueId) {
        requireVenue(venueId);
        store.deleteVenue(venueId);
        publish(Type.VENUE_DELETED, venueId, Map.of());
    }

    @Override
    @Transactional
    public Zone addZone(UUID venueId, String name, int capacity, double areaSquareMeters,
            int alertThresholdPercent) {
        Venue venue = requireVenue(venueId);
        int total = store.findZones(venueId).stream().mapToInt(Zone::capacity).sum() + capacity;
        if (total > venue.capacity()) {
            throw new CapacityExceededException(venue.capacity(), total);
        }
        Zone zone = store.save(Zone.create(venueId, name, capacity, areaSquareMeters, alertThresholdPercent));
        publish(Type.ZONE_ADDED, venueId, Map.of(
                "zoneId", zone.id().toString(),
                "name", zone.name(),
                "capacity", zone.capacity(),
                "areaSquareMeters", zone.areaSquareMeters(),
                "alertThresholdPercent", zone.alertThresholdPercent()));
        return zone;
    }

    @Override
    @Transactional
    public Exit addExit(UUID venueId, UUID zoneId, String name, int capacityPerMinute) {
        getZone(venueId, zoneId);
        Exit exit = store.save(Exit.create(venueId, zoneId, name, capacityPerMinute));
        publish(Type.EXIT_ADDED, venueId, Map.of(
                "exitId", exit.id().toString(),
                "zoneId", zoneId.toString(),
                "name", exit.name(),
                "capacityPerMinute", exit.capacityPerMinute()));
        return exit;
    }

    @Override
    @Transactional
    public Connection connectZones(UUID venueId, UUID fromZoneId, UUID toZoneId, double distanceMeters,
            double widthMeters) {
        getZone(venueId, fromZoneId);
        getZone(venueId, toZoneId);
        Connection connection = Connection.create(venueId, fromZoneId, toZoneId, distanceMeters, widthMeters);
        if (store.findConnections(venueId).stream().anyMatch(c -> c.joins(fromZoneId, toZoneId))) {
            throw new DuplicateConnectionException(fromZoneId, toZoneId);
        }
        Connection saved = store.save(connection);
        publish(Type.CONNECTION_ADDED, venueId, Map.of(
                "connectionId", saved.id().toString(),
                "fromZoneId", fromZoneId.toString(),
                "toZoneId", toZoneId.toString(),
                "distanceMeters", saved.distanceMeters(),
                "widthMeters", saved.widthMeters()));
        return saved;
    }

    // ----- queries -----

    @Override
    @Transactional(readOnly = true)
    public List<Venue> listVenues() {
        return store.findAllVenues();
    }

    @Override
    @Transactional(readOnly = true)
    public Venue getVenue(UUID venueId) {
        return requireVenue(venueId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Zone> listZones(UUID venueId) {
        requireVenue(venueId);
        return store.findZones(venueId);
    }

    @Override
    @Transactional(readOnly = true)
    public Zone getZone(UUID venueId, UUID zoneId) {
        return listZones(venueId).stream()
                .filter(zone -> zone.id().equals(zoneId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Zone", zoneId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Exit> listExits(UUID venueId) {
        requireVenue(venueId);
        return store.findExits(venueId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Connection> listConnections(UUID venueId) {
        requireVenue(venueId);
        return store.findConnections(venueId);
    }

    @Override
    @Transactional(readOnly = true)
    public RouteCheck checkRoutes(UUID venueId) {
        requireVenue(venueId);
        return RouteCheck.of(store.findZones(venueId), store.findExits(venueId), store.findConnections(venueId));
    }

    private Venue requireVenue(UUID venueId) {
        return store.findVenue(venueId).orElseThrow(() -> new NotFoundException("Venue", venueId));
    }

    private void publish(Type type, UUID venueId, Map<String, Object> data) {
        outbox.append(VenueChangedEvent.of(type, venueId, clock.instant(), data));
    }
}
