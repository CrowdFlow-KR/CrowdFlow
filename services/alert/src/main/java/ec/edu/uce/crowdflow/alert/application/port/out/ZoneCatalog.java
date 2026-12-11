package ec.edu.uce.crowdflow.alert.application.port.out;

import ec.edu.uce.crowdflow.alert.domain.model.ZoneCapacity;
import java.util.UUID;

/** Zone capacities owned by the venue service. */
public interface ZoneCatalog {

    ZoneCapacity zone(UUID venueId, UUID zoneId);
}
