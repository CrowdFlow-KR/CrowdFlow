package ec.edu.uce.crowdflow.venue.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.uce.crowdflow.venue.domain.event.VenueChangedEvent;
import ec.edu.uce.crowdflow.venue.domain.event.VenueChangedEvent.Type;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Domain rules of venues, zones, exits, connections and events. Plain Java: no Spring. */
class VenueModelTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");
    private static final UUID VENUE = UUID.randomUUID();
    private static final UUID ZONE = UUID.randomUUID();
    private static final UUID OTHER_ZONE = UUID.randomUUID();

    // ----- Venue -----

    @Test
    void venueTrimsNameAndAddress() {
        Venue venue = Venue.create("  Estadio  ", "  Quito ", 100, NOW);

        assertThat(venue.name()).isEqualTo("Estadio");
        assertThat(venue.address()).isEqualTo("Quito");
        assertThat(venue.id()).isNotNull();
    }

    @Test
    void venueAddressIsOptional() {
        assertThat(Venue.create("Campus", null, 100, NOW).address()).isNull();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void venueCapacityMustBePositive(int capacity) {
        assertThatThrownBy(() -> Venue.create("Campus", null, capacity, NOW))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("capacity");
    }

    @Test
    void venueNameIsRequired() {
        assertThatThrownBy(() -> Venue.create("  ", null, 100, NOW))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");
    }

    // ----- Zone -----

    @ParameterizedTest(name = "{0} people at {1}% -> alert at {2}")
    @CsvSource({
            "300, 80, 240",
            "333, 80, 267", // 266.4 is rounded up: never alert later than the threshold
            "10, 1, 1",
            "10, 100, 10",
            "7, 50, 4"
    })
    void alertOccupancyRoundsUp(int capacity, int percent, int expected) {
        assertThat(Zone.create(VENUE, "Hall", capacity, 100, percent).alertOccupancy()).isEqualTo(expected);
    }

    @Test
    void maxDensityIsPeoplePerSquareMeterWhenFull() {
        assertThat(Zone.create(VENUE, "Hall", 400, 200, 80).maxDensity()).isEqualTo(2.0);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 101, -5})
    void alertThresholdMustBeBetween1And100(int percent) {
        assertThatThrownBy(() -> Zone.create(VENUE, "Hall", 100, 50, percent))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("alertThresholdPercent");
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY})
    void zoneAreaMustBePositive(double area) {
        assertThatThrownBy(() -> Zone.create(VENUE, "Hall", 100, area, 80))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("areaSquareMeters");
    }

    @Test
    void zoneCapacityMustBePositive() {
        assertThatThrownBy(() -> Zone.create(VENUE, "Hall", 0, 50, 80))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void zoneNeedsAVenue() {
        assertThatThrownBy(() -> Zone.create(null, "Hall", 10, 50, 80)).isInstanceOf(NullPointerException.class);
    }

    // ----- Exit -----

    @Test
    void exitCapacityMustBePositive() {
        assertThatThrownBy(() -> Exit.create(VENUE, ZONE, "Gate A", 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("capacityPerMinute");
    }

    @Test
    void exitTrimsName() {
        assertThat(Exit.create(VENUE, ZONE, " Gate A ", 120).name()).isEqualTo("Gate A");
    }

    // ----- Connection -----

    @Test
    void connectionJoinsBothWays() {
        Connection connection = Connection.create(VENUE, ZONE, OTHER_ZONE, 25, 3);

        assertThat(connection.joins(ZONE, OTHER_ZONE)).isTrue();
        assertThat(connection.joins(OTHER_ZONE, ZONE)).isTrue();
        assertThat(connection.joins(ZONE, UUID.randomUUID())).isFalse();
        assertThat(connection.otherEnd(ZONE)).isEqualTo(OTHER_ZONE);
        assertThat(connection.otherEnd(OTHER_ZONE)).isEqualTo(ZONE);
        assertThat(connection.otherEnd(UUID.randomUUID())).isNull();
    }

    @Test
    void zoneCannotConnectToItself() {
        assertThatThrownBy(() -> Connection.create(VENUE, ZONE, ZONE, 10, 2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("itself");
    }

    @Test
    void connectionDistanceAndWidthMustBePositive() {
        assertThatThrownBy(() -> Connection.create(VENUE, ZONE, OTHER_ZONE, 0, 2))
                .hasMessageContaining("distanceMeters");
        assertThatThrownBy(() -> Connection.create(VENUE, ZONE, OTHER_ZONE, 10, -1))
                .hasMessageContaining("widthMeters");
    }

    // ----- Event -----

    @Test
    void eventGetsUniqueIdAndAnImmutableCopyOfItsData() {
        Map<String, Object> data = new HashMap<>(Map.of("name", "Campus"));

        VenueChangedEvent first = VenueChangedEvent.of(Type.VENUE_CREATED, VENUE, NOW, data);
        VenueChangedEvent second = VenueChangedEvent.of(Type.VENUE_CREATED, VENUE, NOW, data);
        data.put("name", "changed");

        assertThat(first.eventId()).isNotEqualTo(second.eventId());
        assertThat(first.data()).containsEntry("name", "Campus");
        assertThatThrownBy(() -> first.data().put("x", 1)).isInstanceOf(UnsupportedOperationException.class);
    }
}
