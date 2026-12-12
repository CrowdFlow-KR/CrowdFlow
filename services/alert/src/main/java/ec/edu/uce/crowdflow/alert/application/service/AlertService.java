package ec.edu.uce.crowdflow.alert.application.service;

import ec.edu.uce.crowdflow.alert.application.port.in.AlertsUseCase;
import ec.edu.uce.crowdflow.alert.application.port.in.NotificationOutcomeUseCase;
import ec.edu.uce.crowdflow.alert.application.port.in.RaiseOccupancyAlertUseCase;
import ec.edu.uce.crowdflow.alert.application.port.out.AlertEvents;
import ec.edu.uce.crowdflow.alert.application.port.out.AlertStore;
import ec.edu.uce.crowdflow.alert.application.port.out.ZoneCatalog;
import ec.edu.uce.crowdflow.alert.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.alert.domain.model.Alert;
import ec.edu.uce.crowdflow.alert.domain.model.NotificationStatus;
import ec.edu.uce.crowdflow.alert.domain.model.Severity;
import ec.edu.uce.crowdflow.alert.domain.model.ZoneCapacity;
import ec.edu.uce.crowdflow.alert.domain.policy.SeverityPolicy;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Alert use cases. One active alert per zone: a new reading updates it instead of opening another,
 * so the operator and the notification channel are not flooded. The alert is saved before the
 * event is published: if Kafka is down the alert still reaches the dashboard (RNF-03).
 */
public class AlertService implements RaiseOccupancyAlertUseCase, AlertsUseCase, NotificationOutcomeUseCase {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    private final AlertStore alerts;
    private final ZoneCatalog zones;
    private final AlertEvents events;
    private final SeverityPolicy policy;
    private final Clock clock;

    public AlertService(AlertStore alerts, ZoneCatalog zones, AlertEvents events, SeverityPolicy policy, Clock clock) {
        this.alerts = alerts;
        this.zones = zones;
        this.events = events;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public Optional<Alert> reportOccupancy(UUID venueId, UUID zoneId, int occupancy) {
        if (occupancy < 0) {
            throw new IllegalArgumentException("occupancy cannot be negative");
        }
        ZoneCapacity zone = zones.zone(venueId, zoneId);
        Optional<Severity> severity = policy.evaluate(zone, occupancy);
        if (severity.isEmpty()) {
            return Optional.empty();
        }
        Optional<Alert> active = alerts.findByVenue(venueId).stream()
                .filter(alert -> alert.zoneId().equals(zoneId) && alert.isActive())
                .findFirst();
        if (active.isPresent()) {
            return Optional.of(alerts.save(active.get().update(severity.get(), occupancy)));
        }
        Alert alert = alerts.save(Alert.open(zone, severity.get(), occupancy, clock.instant()));
        events.alertCreated(alert);
        return Optional.of(alert);
    }

    @Override
    public List<Alert> list(UUID venueId, boolean activeOnly) {
        return alerts.findByVenue(venueId).stream()
                .filter(alert -> !activeOnly || alert.isActive())
                .sorted(Comparator.comparing(Alert::openedAt).reversed())
                .toList();
    }

    @Override
    public Alert get(UUID alertId) {
        return alerts.find(alertId).orElseThrow(() -> new NotFoundException("Alert " + alertId + " not found"));
    }

    @Override
    public Alert acknowledge(UUID alertId, String operator) {
        return alerts.save(get(alertId).acknowledge(operator, clock.instant()));
    }

    @Override
    public Alert resolve(UUID alertId) {
        return alerts.save(get(alertId).resolve(clock.instant()));
    }

    @Override
    public void notificationSent(UUID alertId) {
        alerts.find(alertId).ifPresent(alert -> alerts.save(alert.withNotification(NotificationStatus.SENT)));
    }

    @Override
    public void notificationFailed(UUID alertId, String reason) {
        log.warn("Notification of alert {} failed ({}): flagged for a manual call", alertId, reason);
        alerts.find(alertId).ifPresent(alert -> alerts.save(alert.withNotification(NotificationStatus.FAILED)));
    }
}
