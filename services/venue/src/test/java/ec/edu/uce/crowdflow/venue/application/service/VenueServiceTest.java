package ec.edu.uce.crowdflow.venue.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tests the use cases with in-memory adapters: no Spring, no database, no Kafka. */
class VenueServiceTest {

    private final InMemoryStore store = new InMemoryStore();
    private final List<VenueChangedEvent> outbox = new ArrayList<>();
    private VenueService service;

    @BeforeEach
    void setUp() {
        VenueEventOutbox recordingOutbox = outbox::add;
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC);
        service = new VenueService(store, recordingOutbox, clock);
    }

    @Test
    void createVenueRecordsVenueCreatedEvent() {
        Venue venue = service.createVenue("Estadio Olimpico Atahualpa", "Quito", 35_000);

        assertThat(outbox).singleElement().satisfies(event -> {
            assertThat(event.type()).isEqualTo(Type.VENUE_CREATED);
            assertThat(event.venueId()).isEqualTo(venue.id());
            assertThat(event.data()).containsEntry("capacity", 35_000);
        });
    }

    @Test
    void addZoneComputesAlertOccupancyAndRecordsEvent() {
        Venue venue = service.createVenue("Campus UCE", null, 1_000);

        Zone zone = service.addZone(venue.id(), "Main hall", 300, 150, 80);

        assertThat(zone.alertOccupancy()).isEqualTo(240);
        assertThat(outbox).extracting(VenueChangedEvent::type).containsExactly(Type.VENUE_CREATED, Type.ZONE_ADDED);
        assertThat(outbox.get(1).data()).containsEntry("areaSquareMeters", 150.0);
    }

    @Test
    void zonesCannotExceedVenueCapacity() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        service.addZone(venue.id(), "North", 300, 100, 80);

        assertThatThrownBy(() -> service.addZone(venue.id(), "South", 250, 100, 80))
                .isInstanceOf(CapacityExceededException.class);
    }

    @Test
    void zonesCanFillTheVenueExactly() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        service.addZone(venue.id(), "North", 300, 100, 80);

        assertThat(service.addZone(venue.id(), "South", 200, 100, 80).capacity()).isEqualTo(200);
    }

    @Test
    void addExitStoresItAndRecordsEvent() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        Zone zone = service.addZone(venue.id(), "North", 300, 100, 80);

        Exit exit = service.addExit(venue.id(), zone.id(), "Gate A", 120);

        assertThat(service.listExits(venue.id())).containsExactly(exit);
        assertThat(outbox).last().satisfies(event -> {
            assertThat(event.type()).isEqualTo(Type.EXIT_ADDED);
            assertThat(event.data()).containsEntry("zoneId", zone.id().toString())
                    .containsEntry("capacityPerMinute", 120);
        });
    }

    @Test
    void exitMustBelongToAZoneOfTheSameVenue() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        Venue other = service.createVenue("Other", null, 500);
        Zone otherZone = service.addZone(other.id(), "Elsewhere", 100, 50, 80);

        assertThatThrownBy(() -> service.addExit(venue.id(), otherZone.id(), "Gate A", 120))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void connectZonesStoresItAndRecordsEvent() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        Zone north = service.addZone(venue.id(), "North", 200, 100, 80);
        Zone south = service.addZone(venue.id(), "South", 200, 100, 80);

        Connection connection = service.connectZones(venue.id(), north.id(), south.id(), 30, 2.5);

        assertThat(service.listConnections(venue.id())).containsExactly(connection);
        assertThat(outbox).last().satisfies(event -> {
            assertThat(event.type()).isEqualTo(Type.CONNECTION_ADDED);
            assertThat(event.data()).containsEntry("fromZoneId", north.id().toString())
                    .containsEntry("distanceMeters", 30.0);
        });
    }

    @Test
    void sameConnectionCannotBeAddedTwiceInEitherDirection() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        Zone north = service.addZone(venue.id(), "North", 200, 100, 80);
        Zone south = service.addZone(venue.id(), "South", 200, 100, 80);
        service.connectZones(venue.id(), north.id(), south.id(), 30, 2.5);

        assertThatThrownBy(() -> service.connectZones(venue.id(), south.id(), north.id(), 30, 2.5))
                .isInstanceOf(DuplicateConnectionException.class);
    }

    @Test
    void connectionsOnlyJoinZonesOfTheSameVenue() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        Venue other = service.createVenue("Other", null, 500);
        Zone north = service.addZone(venue.id(), "North", 200, 100, 80);
        Zone elsewhere = service.addZone(other.id(), "Elsewhere", 100, 50, 80);

        assertThatThrownBy(() -> service.connectZones(venue.id(), north.id(), elsewhere.id(), 10, 2))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void routeCheckReportsZonesThatCannotReachAnExit() {
        Venue venue = service.createVenue("Campus UCE", null, 900);
        Zone lobby = service.addZone(venue.id(), "Lobby", 300, 100, 80);
        Zone hall = service.addZone(venue.id(), "Hall", 300, 100, 80);
        Zone storage = service.addZone(venue.id(), "Storage", 300, 100, 80);
        service.addExit(venue.id(), lobby.id(), "Main gate", 120);
        service.connectZones(venue.id(), hall.id(), lobby.id(), 20, 3);

        RouteCheck check = service.checkRoutes(venue.id());

        assertThat(check.valid()).isFalse();
        assertThat(check.zonesWithoutExit()).containsExactly(storage.id());
    }

    @Test
    void queriesReturnZonesOfTheVenue() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        Zone zone = service.addZone(venue.id(), "North", 300, 100, 80);

        assertThat(service.listZones(venue.id())).containsExactly(zone);
        assertThat(service.getZone(venue.id(), zone.id())).isEqualTo(zone);
        assertThat(service.getVenue(venue.id())).isEqualTo(venue);
        assertThatThrownBy(() -> service.getZone(venue.id(), UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void deleteVenueRemovesItAndRecordsEvent() {
        Venue venue = service.createVenue("Campus UCE", null, 500);

        service.deleteVenue(venue.id());

        assertThat(service.listVenues()).isEmpty();
        assertThat(outbox).last().extracting(VenueChangedEvent::type).isEqualTo(Type.VENUE_DELETED);
    }

    @Test
    void deletingUnknownVenueRecordsNoEvent() {
        assertThatThrownBy(() -> service.deleteVenue(UUID.randomUUID())).isInstanceOf(NotFoundException.class);
        assertThat(outbox).isEmpty();
    }

    @Test
    void unknownVenueIsNotFound() {
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> service.getVenue(unknown)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.listConnections(unknown)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.checkRoutes(unknown)).isInstanceOf(NotFoundException.class);
    }

    private static final class InMemoryStore implements VenueStore {
        private final Map<UUID, Venue> venues = new LinkedHashMap<>();
        private final Map<UUID, Zone> zones = new LinkedHashMap<>();
        private final Map<UUID, Exit> exits = new LinkedHashMap<>();
        private final Map<UUID, Connection> connections = new LinkedHashMap<>();

        public Venue save(Venue venue) {
            venues.put(venue.id(), venue);
            return venue;
        }

        public Optional<Venue> findVenue(UUID venueId) {
            return Optional.ofNullable(venues.get(venueId));
        }

        public List<Venue> findAllVenues() {
            return venues.values().stream().sorted(Comparator.comparing(Venue::name)).toList();
        }

        public void deleteVenue(UUID venueId) {
            connections.values().removeIf(c -> c.venueId().equals(venueId));
            exits.values().removeIf(e -> e.venueId().equals(venueId));
            zones.values().removeIf(z -> z.venueId().equals(venueId));
            venues.remove(venueId);
        }

        public Zone save(Zone zone) {
            zones.put(zone.id(), zone);
            return zone;
        }

        public List<Zone> findZones(UUID venueId) {
            return zones.values().stream().filter(z -> z.venueId().equals(venueId)).toList();
        }

        public Exit save(Exit exit) {
            exits.put(exit.id(), exit);
            return exit;
        }

        public List<Exit> findExits(UUID venueId) {
            return exits.values().stream().filter(e -> e.venueId().equals(venueId)).toList();
        }

        public Connection save(Connection connection) {
            connections.put(connection.id(), connection);
            return connection;
        }

        public List<Connection> findConnections(UUID venueId) {
            return connections.values().stream().filter(c -> c.venueId().equals(venueId)).toList();
        }
    }
}
