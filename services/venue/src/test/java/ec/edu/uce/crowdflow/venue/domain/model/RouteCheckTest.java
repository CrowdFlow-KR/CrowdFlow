package ec.edu.uce.crowdflow.venue.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** RF-10: every zone must reach an exit through the zone graph. */
class RouteCheckTest {

    private static final UUID VENUE = UUID.randomUUID();

    private final Zone lobby = zone("Lobby");
    private final Zone hall = zone("Hall");
    private final Zone stage = zone("Stage");
    private final Zone storage = zone("Storage");

    @Test
    void zonesReachTheExitThroughAChain() {
        // stage - hall - lobby -> exit
        RouteCheck check = RouteCheck.of(List.of(lobby, hall, stage),
                List.of(exit(lobby)),
                List.of(connect(stage, hall), connect(hall, lobby)));

        assertThat(check.valid()).isTrue();
        assertThat(check.zonesWithoutExit()).isEmpty();
    }

    @Test
    void connectionsWorkInBothDirections() {
        // Declared lobby -> hall, but people in hall can still walk to the lobby exit.
        RouteCheck check = RouteCheck.of(List.of(lobby, hall), List.of(exit(lobby)), List.of(connect(lobby, hall)));

        assertThat(check.valid()).isTrue();
    }

    @Test
    void isolatedZonesAreReported() {
        RouteCheck check = RouteCheck.of(List.of(lobby, hall, stage, storage),
                List.of(exit(lobby)),
                List.of(connect(hall, lobby), connect(stage, storage)));

        assertThat(check.valid()).isFalse();
        assertThat(check.zonesWithoutExit()).containsExactly(stage.id(), storage.id());
    }

    @Test
    void venueWithoutExitsHasNoRoute() {
        RouteCheck check = RouteCheck.of(List.of(lobby, hall), List.of(), List.of(connect(lobby, hall)));

        assertThat(check.zonesWithoutExit()).containsExactly(lobby.id(), hall.id());
    }

    @Test
    void everyZoneWithItsOwnExitIsValidWithoutConnections() {
        RouteCheck check = RouteCheck.of(List.of(lobby, hall), List.of(exit(lobby), exit(hall)), List.of());

        assertThat(check.valid()).isTrue();
    }

    @Test
    void cyclesDoNotLoopForever() {
        RouteCheck check = RouteCheck.of(List.of(lobby, hall, stage), List.of(exit(lobby)),
                List.of(connect(lobby, hall), connect(hall, stage), connect(stage, lobby)));

        assertThat(check.valid()).isTrue();
    }

    @Test
    void emptyVenueIsValid() {
        assertThat(RouteCheck.of(List.of(), List.of(), List.of()).valid()).isTrue();
    }

    private static Zone zone(String name) {
        return Zone.create(VENUE, name, 100, 50, 80);
    }

    private static Exit exit(Zone zone) {
        return Exit.create(VENUE, zone.id(), "Exit of " + zone.name(), 60);
    }

    private static Connection connect(Zone a, Zone b) {
        return Connection.create(VENUE, a.id(), b.id(), 10, 2);
    }
}
