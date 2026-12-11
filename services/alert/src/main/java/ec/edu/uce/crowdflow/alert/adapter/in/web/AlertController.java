package ec.edu.uce.crowdflow.alert.adapter.in.web;

import ec.edu.uce.crowdflow.alert.application.port.in.AlertsUseCase;
import ec.edu.uce.crowdflow.alert.application.port.in.RaiseOccupancyAlertUseCase;
import ec.edu.uce.crowdflow.alert.domain.model.Alert;
import ec.edu.uce.crowdflow.alert.domain.model.AlertStatus;
import ec.edu.uce.crowdflow.alert.domain.model.NotificationStatus;
import ec.edu.uce.crowdflow.alert.domain.model.Severity;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * RF-27. Every role reads, acknowledges and resolves alerts: the emergency operator is who acts on them.
 * Head counts come from the density pipeline later; today an operator or an admin reports them.
 */
@RestController
@RequestMapping("/api/alerts")
class AlertController {

    private static final String CAN_REPORT = "hasAnyRole('SUPER_ADMIN', 'VENUE_ADMIN', 'EMERGENCY_OPERATOR')";

    private final RaiseOccupancyAlertUseCase raise;
    private final AlertsUseCase alerts;

    AlertController(RaiseOccupancyAlertUseCase raise, AlertsUseCase alerts) {
        this.raise = raise;
        this.alerts = alerts;
    }

    @PostMapping("/occupancy")
    @PreAuthorize(CAN_REPORT)
    @Operation(summary = "Report a head count: 201 with the alert when the zone crosses its threshold, 204 otherwise")
    ResponseEntity<AlertResponse> reportOccupancy(@Valid @RequestBody OccupancyRequest request) {
        return raise.reportOccupancy(request.venueId(), request.zoneId(), request.occupancy())
                .map(alert -> ResponseEntity.status(HttpStatus.CREATED).body(AlertResponse.from(alert)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping
    @Operation(summary = "Alerts of a venue, newest first; active only by default")
    List<AlertResponse> list(@RequestParam UUID venueId, @RequestParam(defaultValue = "true") boolean activeOnly) {
        return alerts.list(venueId, activeOnly).stream().map(AlertResponse::from).toList();
    }

    @GetMapping("/{alertId}")
    AlertResponse get(@PathVariable UUID alertId) {
        return AlertResponse.from(alerts.get(alertId));
    }

    @PostMapping("/{alertId}/acknowledge")
    @Operation(summary = "The operator has seen the alert and is acting on it")
    AlertResponse acknowledge(@PathVariable UUID alertId, @AuthenticationPrincipal Jwt user) {
        String operator = user.getClaimAsString("email") != null ? user.getClaimAsString("email") : user.getSubject();
        return AlertResponse.from(alerts.acknowledge(alertId, operator));
    }

    @PostMapping("/{alertId}/resolve")
    @Operation(summary = "The zone is back under its threshold")
    AlertResponse resolve(@PathVariable UUID alertId) {
        return AlertResponse.from(alerts.resolve(alertId));
    }

    record OccupancyRequest(@NotNull UUID venueId, @NotNull UUID zoneId, @PositiveOrZero int occupancy) {
    }

    record AlertResponse(UUID id, UUID venueId, UUID zoneId, String zoneName, Severity severity, int occupancy,
            int capacity, String message, AlertStatus status, NotificationStatus notificationStatus, Instant openedAt,
            String acknowledgedBy, Instant acknowledgedAt, Instant resolvedAt) {

        static AlertResponse from(Alert a) {
            return new AlertResponse(a.id(), a.venueId(), a.zoneId(), a.zoneName(), a.severity(), a.occupancy(),
                    a.capacity(), a.message(), a.status(), a.notificationStatus(), a.openedAt(), a.acknowledgedBy(),
                    a.acknowledgedAt(), a.resolvedAt());
        }
    }
}
