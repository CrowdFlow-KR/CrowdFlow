package ec.edu.uce.crowdflow.alert.application.port.in;

import ec.edu.uce.crowdflow.alert.domain.model.Alert;
import java.util.Optional;
import java.util.UUID;

/** A head count for a zone arrives; an alert is opened (or updated) when it crosses the threshold. */
public interface RaiseOccupancyAlertUseCase {

    /** Empty when the count is under the zone's threshold. */
    Optional<Alert> reportOccupancy(UUID venueId, UUID zoneId, int occupancy);
}
