package ec.edu.uce.crowdflow.alert.application.port.out;

import ec.edu.uce.crowdflow.alert.domain.model.Alert;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Repository port; DynamoDB in every environment, DynamoDB Local in tests. */
public interface AlertStore {

    Alert save(Alert alert);

    Optional<Alert> find(UUID alertId);

    List<Alert> findByVenue(UUID venueId);
}
