package ec.edu.uce.crowdflow.alert.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uce.crowdflow.alert.domain.model.Severity;
import ec.edu.uce.crowdflow.alert.domain.model.ZoneCapacity;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ThresholdSeverityPolicyTest {

    private static final ZoneCapacity ZONE = new ZoneCapacity(UUID.randomUUID(), UUID.randomUUID(), "Stage", 100, 80);
    private final SeverityPolicy policy = new ThresholdSeverityPolicy();

    @ParameterizedTest
    @CsvSource({"0,", "79,", "80,WARNING", "99,WARNING", "100,CRITICAL", "150,CRITICAL"})
    void severityFollowsTheZoneThresholds(int occupancy, Severity expected) {
        assertThat(policy.evaluate(ZONE, occupancy).orElse(null)).isEqualTo(expected);
    }
}
