package ec.edu.uce.crowdflow.venue.application.port.in;

import ec.edu.uce.crowdflow.venue.domain.model.Exit;
import ec.edu.uce.crowdflow.venue.domain.model.Venue;
import ec.edu.uce.crowdflow.venue.domain.model.Zone;
import java.util.UUID;

/** Write side: every command also records a venue.changed event. */
public interface ManageVenuesUseCase {

    Venue createVenue(String name, String address, int capacity);

    void deleteVenue(UUID venueId);

    Zone addZone(UUID venueId, String name, int capacity, int alertThresholdPercent);

    Exit addExit(UUID venueId, UUID zoneId, String name, int widthCm);
}
