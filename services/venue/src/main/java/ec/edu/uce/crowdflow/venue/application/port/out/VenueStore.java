package ec.edu.uce.crowdflow.venue.application.port.out;

import ec.edu.uce.crowdflow.venue.domain.model.Connection;
import ec.edu.uce.crowdflow.venue.domain.model.Exit;
import ec.edu.uce.crowdflow.venue.domain.model.Venue;
import ec.edu.uce.crowdflow.venue.domain.model.Zone;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for the venue aggregate (venue + zones + exits + connections). */
public interface VenueStore {

    Venue save(Venue venue);

    Optional<Venue> findVenue(UUID venueId);

    List<Venue> findAllVenues();

    /** Deletes the venue with its zones, exits and connections. */
    void deleteVenue(UUID venueId);

    Zone save(Zone zone);

    List<Zone> findZones(UUID venueId);

    Exit save(Exit exit);

    List<Exit> findExits(UUID venueId);

    Connection save(Connection connection);

    List<Connection> findConnections(UUID venueId);
}
