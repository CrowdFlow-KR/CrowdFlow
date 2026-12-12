package ec.edu.uce.crowdflow.alert.application.port.in;

import ec.edu.uce.crowdflow.alert.domain.model.Alert;
import java.util.List;
import java.util.UUID;

/** What the operator does with alerts on the dashboard. */
public interface AlertsUseCase {

    List<Alert> list(UUID venueId, boolean activeOnly);

    Alert get(UUID alertId);

    Alert acknowledge(UUID alertId, String operator);

    Alert resolve(UUID alertId);
}
