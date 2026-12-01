package ec.edu.uce.crowdflow.venue.application.port.in;

import ec.edu.uce.crowdflow.venue.domain.model.Connection;
import ec.edu.uce.crowdflow.venue.domain.model.Exit;
import ec.edu.uce.crowdflow.venue.domain.model.RouteCheck;
import ec.edu.uce.crowdflow.venue.domain.model.Venue;
import ec.edu.uce.crowdflow.venue.domain.model.Zone;
import java.util.List;
import java.util.UUID;

public interface QueryVenuesUseCase {

    List<Venue> listVenues();

    Venue getVenue(UUID venueId);

    List<Zone> listZones(UUID venueId);

    Zone getZone(UUID venueId, UUID zoneId);

    List<Exit> listExits(UUID venueId);

    List<Connection> listConnections(UUID venueId);

    /** RF-10: which zones have no path to an exit. */
    RouteCheck checkRoutes(UUID venueId);
}
