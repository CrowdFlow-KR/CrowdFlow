package ec.edu.uce.crowdflow.alert.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AlertTest {

    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final ZoneCapacity ZONE = new ZoneCapacity(UUID.randomUUID(), UUID.randomUUID(), "Stage", 100, 80);

    @Test
    void aNewAlertIsOpenWithItsNotificationPending() {
        Alert alert = Alert.open(ZONE, Severity.WARNING, 85, NOW);

        assertThat(alert.status()).isEqualTo(AlertStatus.OPEN);
        assertThat(alert.notificationStatus()).isEqualTo(NotificationStatus.PENDING);
        assertThat(alert.isActive()).isTrue();
        assertThat(alert.message()).isEqualTo("Zone Stage has 85 of 100 people (WARNING)");
    }

    @Test
    void lifeCycleGoesOpenAcknowledgedResolved() {
        Alert acknowledged = Alert.open(ZONE, Severity.WARNING, 85, NOW).acknowledge("op@crowdflow.dev", NOW);
        Alert resolved = acknowledged.resolve(NOW.plusSeconds(60));

        assertThat(acknowledged.status()).isEqualTo(AlertStatus.ACKNOWLEDGED);
        assertThat(acknowledged.acknowledgedBy()).isEqualTo("op@crowdflow.dev");
        assertThat(resolved.status()).isEqualTo(AlertStatus.RESOLVED);
        assertThat(resolved.isActive()).isFalse();
        assertThatThrownBy(() -> acknowledged.acknowledge("other", NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> resolved.resolve(NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anUpdateNeverLowersTheSeverity() {
        Alert critical = Alert.open(ZONE, Severity.CRITICAL, 100, NOW);

        Alert updated = critical.update(Severity.WARNING, 90);

        assertThat(updated.severity()).isEqualTo(Severity.CRITICAL);
        assertThat(updated.occupancy()).isEqualTo(90);
        assertThat(Alert.open(ZONE, Severity.WARNING, 80, NOW).update(Severity.CRITICAL, 101).severity())
                .isEqualTo(Severity.CRITICAL);
    }

    @Test
    void theSagaOutcomeIsRecorded() {
        Alert alert = Alert.open(ZONE, Severity.WARNING, 85, NOW);

        assertThat(alert.withNotification(NotificationStatus.FAILED).notificationStatus())
                .isEqualTo(NotificationStatus.FAILED);
    }

    @Test
    void invalidValuesAreRejected() {
        assertThatThrownBy(() -> Alert.open(ZONE, Severity.WARNING, -1, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ZoneCapacity(UUID.randomUUID(), UUID.randomUUID(), "A", 0, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ZoneCapacity(UUID.randomUUID(), UUID.randomUUID(), "A", 10, 11))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
