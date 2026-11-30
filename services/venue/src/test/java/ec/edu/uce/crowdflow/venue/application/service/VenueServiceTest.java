package ec.edu.uce.crowdflow.venue.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.uce.crowdflow.venue.application.port.out.VenueEventOutbox;
import ec.edu.uce.crowdflow.venue.application.port.out.VenueStore;
import ec.edu.uce.crowdflow.venue.domain.event.VenueChangedEvent;
import ec.edu.uce.crowdflow.venue.domain.event.VenueChangedEvent.Type;
import ec.edu.uce.crowdflow.venue.domain.exception.CapacityExceededException;
import ec.edu.uce.crowdflow.venue.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.venue.domain.model.Exit;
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

        Zone zone = service.addZone(venue.id(), "Main hall", 300, 80);

        assertThat(zone.alertOccupancy()).isEqualTo(240);
        assertThat(outbox).extracting(VenueChangedEvent::type).containsExactly(Type.VENUE_CREATED, Type.ZONE_ADDED);
    }

    @Test
    void zonesCannotExceedVenueCapacity() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        service.addZone(venue.id(), "North", 300, 80);

        assertThatThrownBy(() -> service.addZone(venue.id(), "South", 250, 80))
                .isInstanceOf(CapacityExceededException.class);
    }

    @Test
    void exitMustBelongToAZoneOfTheSameVenue() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        Venue other = service.createVenue("Other", null, 500);
        Zone otherZone = service.addZone(other.id(), "Elsewhere", 100, 80);

        assertThatThrownBy(() -> service.addExit(venue.id(), otherZone.id(), "Gate A", 180))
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
    void addExitStoresItAndRecordsEvent() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        Zone zone = service.addZone(venue.id(), "North", 300, 80);

        Exit exit = service.addExit(venue.id(), zone.id(), "Gate A", 180);

        assertThat(service.listExits(venue.id())).containsExactly(exit);
        assertThat(outbox).last().satisfies(event -> {
            assertThat(event.type()).isEqualTo(Type.EXIT_ADDED);
            assertThat(event.data()).containsEntry("zoneId", zone.id().toString()).containsEntry("widthCm", 180);
        });
    }

    @Test
    void queriesReturnZonesOfTheVenue() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        Zone zone = service.addZone(venue.id(), "North", 300, 80);

        assertThat(service.listZones(venue.id())).containsExactly(zone);
        assertThat(service.getZone(venue.id(), zone.id())).isEqualTo(zone);
        assertThat(service.getVenue(venue.id())).isEqualTo(venue);
        assertThatThrownBy(() -> service.getZone(venue.id(), UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void zonesCanFillTheVenueExactly() {
        Venue venue = service.createVenue("Campus UCE", null, 500);
        service.addZone(venue.id(), "North", 300, 80);

        assertThat(service.addZone(venue.id(), "South", 200, 80).capacity()).isEqualTo(200);
    }

    @Test
    void deletingUnknownVenueRecordsNoEvent() {
        assertThatThrownBy(() -> service.deleteVenue(UUID.randomUUID())).isInstanceOf(NotFoundException.class);
        assertThat(outbox).isEmpty();
    }

    @Test
    void unknownVenueIsNotFound() {
        assertThatThrownBy(() -> service.getVenue(UUID.randomUUID())).isInstanceOf(NotFoundException.class);
    }

    private static final class InMemoryStore implements VenueStore {
        private final Map<UUID, Venue> venues = new LinkedHashMap<>();
        private final Map<UUID, Zone> zones = new LinkedHashMap<>();
        private final Map<UUID, Exit> exits = new LinkedHashMap<>();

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
    }
}
