package ec.edu.uce.crowdflow.venue.domain.model;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * RF-10: every zone must have a path to an exit. Walks the zone graph backwards from the zones
 * that have an exit (breadth-first search); any zone it does not reach would trap people.
 */
public record RouteCheck(List<UUID> zonesWithoutExit) {

    public RouteCheck {
        zonesWithoutExit = List.copyOf(zonesWithoutExit);
    }

    public boolean valid() {
        return zonesWithoutExit.isEmpty();
    }

    public static RouteCheck of(Collection<Zone> zones, Collection<Exit> exits, Collection<Connection> connections) {
        Set<UUID> reached = new HashSet<>();
        Deque<UUID> pending = new ArrayDeque<>();
        for (Exit exit : exits) {
            if (reached.add(exit.zoneId())) {
                pending.add(exit.zoneId());
            }
        }
        while (!pending.isEmpty()) {
            UUID zone = pending.poll();
            for (Connection connection : connections) {
                UUID neighbour = connection.otherEnd(zone);
                if (neighbour != null && reached.add(neighbour)) {
                    pending.add(neighbour);
                }
            }
        }
        return new RouteCheck(zones.stream()
                .filter(zone -> !reached.contains(zone.id()))
                .map(Zone::id)
                .toList());
    }
}
