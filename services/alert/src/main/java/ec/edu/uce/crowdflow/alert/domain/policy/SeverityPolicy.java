package ec.edu.uce.crowdflow.alert.domain.policy;

import ec.edu.uce.crowdflow.alert.domain.model.Severity;
import ec.edu.uce.crowdflow.alert.domain.model.ZoneCapacity;
import java.util.Optional;

/** Strategy: decides whether a head count deserves an alert, and how serious it is. */
public interface SeverityPolicy {

    Optional<Severity> evaluate(ZoneCapacity zone, int occupancy);
}
