package ec.edu.uce.crowdflow.alert.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.uce.crowdflow.alert.application.port.out.AlertEvents;
import ec.edu.uce.crowdflow.alert.application.port.out.AlertStore;
import ec.edu.uce.crowdflow.alert.application.port.out.ZoneCatalog;
import ec.edu.uce.crowdflow.alert.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.alert.domain.model.Alert;
import ec.edu.uce.crowdflow.alert.domain.model.AlertStatus;
import ec.edu.uce.crowdflow.alert.domain.model.NotificationStatus;
import ec.edu.uce.crowdflow.alert.domain.model.Severity;
import ec.edu.uce.crowdflow.alert.domain.model.ZoneCapacity;
import ec.edu.uce.crowdflow.alert.domain.policy.ThresholdSeverityPolicy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Use cases with in-memory adapters (no Spring, no AWS). */
class AlertServiceTest {

    private static final UUID VENUE = UUID.randomUUID();
    private static final ZoneCapacity ZONE = new ZoneCapacity(VENUE, UUID.randomUUID(), "Stage", 100, 80);

    private final InMemoryStore store = new InMemoryStore();
    private final List<Alert> published = new ArrayList<>();
    private final ZoneCatalog zones = (venueId, zoneId) -> {
        if (!zoneId.equals(ZONE.zoneId())) {
            throw new NotFoundException("Zone not found");
        }
        return ZONE;
    };
    private final AlertEvents events = published::add;
    private final AlertService service = new AlertService(store, zones, events, new ThresholdSeverityPolicy(),
            Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), ZoneOffset.UTC));

    @Test
    void aCountUnderTheThresholdRaisesNothing() {
        assertThat(service.reportOccupancy(VENUE, ZONE.zoneId(), 79)).isEmpty();
        assertThat(published).isEmpty();
    }

    @Test
    void crossingTheThresholdOpensOneAlertAndStartsTheSaga() {
        Alert alert = service.reportOccupancy(VENUE, ZONE.zoneId(), 85).orElseThrow();

        assertThat(alert.severity()).isEqualTo(Severity.WARNING);
        assertThat(published).containsExactly(alert);
        assertThat(service.list(VENUE, true)).containsExactly(alert);
    }

    @Test
    void aSecondReadingUpdatesTheActiveAlertInsteadOfOpeningAnother() {
        Alert first = service.reportOccupancy(VENUE, ZONE.zoneId(), 85).orElseThrow();

        Alert second = service.reportOccupancy(VENUE, ZONE.zoneId(), 120).orElseThrow();

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(second.severity()).isEqualTo(Severity.CRITICAL);
        assertThat(published).hasSize(1);
        assertThat(service.list(VENUE, false)).hasSize(1);
    }

    @Test
    void aResolvedAlertLetsANewOneOpen() {
        Alert first = service.reportOccupancy(VENUE, ZONE.zoneId(), 85).orElseThrow();
        service.resolve(first.id());

        Alert second = service.reportOccupancy(VENUE, ZONE.zoneId(), 90).orElseThrow();

        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(service.list(VENUE, true)).containsExactly(second);
        assertThat(service.list(VENUE, false)).hasSize(2);
    }

    @Test
    void theOperatorAcknowledgesAndResolves() {
        Alert alert = service.reportOccupancy(VENUE, ZONE.zoneId(), 85).orElseThrow();

        assertThat(service.acknowledge(alert.id(), "op").status()).isEqualTo(AlertStatus.ACKNOWLEDGED);
        assertThat(service.resolve(alert.id()).status()).isEqualTo(AlertStatus.RESOLVED);
        assertThat(service.list(VENUE, true)).isEmpty();
    }

    @Test
    void sagaRepliesUpdateTheAlert() {
        Alert sent = service.reportOccupancy(VENUE, ZONE.zoneId(), 85).orElseThrow();
        service.notificationSent(sent.id());
        assertThat(service.get(sent.id()).notificationStatus()).isEqualTo(NotificationStatus.SENT);

        service.notificationFailed(sent.id(), "n8n down");
        assertThat(service.get(sent.id()).notificationStatus()).isEqualTo(NotificationStatus.FAILED);

        service.notificationSent(UUID.randomUUID()); // unknown alert: ignored
    }

    @Test
    void errors() {
        assertThatThrownBy(() -> service.get(UUID.randomUUID())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.reportOccupancy(VENUE, UUID.randomUUID(), 90)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.reportOccupancy(VENUE, ZONE.zoneId(), -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    static final class InMemoryStore implements AlertStore {
        private final Map<UUID, Alert> alerts = new LinkedHashMap<>();

        @Override
        public Alert save(Alert alert) {
            alerts.put(alert.id(), alert);
            return alert;
        }

        @Override
        public Optional<Alert> find(UUID alertId) {
            return Optional.ofNullable(alerts.get(alertId));
        }

        @Override
        public List<Alert> findByVenue(UUID venueId) {
            return alerts.values().stream().filter(a -> a.venueId().equals(venueId)).toList();
        }
    }
}
