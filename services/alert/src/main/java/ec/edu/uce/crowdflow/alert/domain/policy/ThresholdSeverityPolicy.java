package ec.edu.uce.crowdflow.alert.domain.policy;

import ec.edu.uce.crowdflow.alert.domain.model.Severity;
import ec.edu.uce.crowdflow.alert.domain.model.ZoneCapacity;
import java.util.Optional;

/** Default rule: WARNING from the zone's alert occupancy, CRITICAL from its capacity. */
public class ThresholdSeverityPolicy implements SeverityPolicy {

    @Override
    public Optional<Severity> evaluate(ZoneCapacity zone, int occupancy) {
        if (occupancy >= zone.capacity()) {
            return Optional.of(Severity.CRITICAL);
        }
        if (occupancy >= zone.alertOccupancy()) {
            return Optional.of(Severity.WARNING);
        }
        return Optional.empty();
    }
}
