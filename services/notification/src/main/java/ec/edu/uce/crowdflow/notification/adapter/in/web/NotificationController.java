package ec.edu.uce.crowdflow.notification.adapter.in.web;

import ec.edu.uce.crowdflow.notification.application.port.in.ChannelsUseCase;
import ec.edu.uce.crowdflow.notification.domain.model.Channel;
import ec.edu.uce.crowdflow.notification.domain.model.ChannelType;
import ec.edu.uce.crowdflow.notification.domain.model.Delivery;
import ec.edu.uce.crowdflow.notification.domain.model.DeliveryStatus;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** RF-28. Admins choose where the alerts of a venue go; every role sees what was sent. */
@RestController
@RequestMapping("/api/notifications")
class NotificationController {

    private static final String CAN_CONFIGURE = "hasAnyRole('SUPER_ADMIN', 'VENUE_ADMIN')";

    private final ChannelsUseCase notifications;

    NotificationController(ChannelsUseCase notifications) {
        this.notifications = notifications;
    }

    @GetMapping("/channels")
    @Operation(summary = "Channels of a venue, including the ones for every venue")
    List<ChannelResponse> channels(@RequestParam UUID venueId) {
        return notifications.channels(venueId).stream().map(ChannelResponse::from).toList();
    }

    @PostMapping("/channels")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(CAN_CONFIGURE)
    @Operation(summary = "Add a channel (SUPER_ADMIN, VENUE_ADMIN); venueId empty = every venue")
    ChannelResponse addChannel(@Valid @RequestBody ChannelRequest request) {
        return ChannelResponse.from(notifications.addChannel(request.venueId(), request.type(), request.target()));
    }

    @DeleteMapping("/channels/{channelId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(CAN_CONFIGURE)
    void removeChannel(@PathVariable UUID channelId) {
        notifications.removeChannel(channelId);
    }

    @GetMapping("/deliveries")
    @Operation(summary = "Delivery log of a venue, newest first")
    List<DeliveryResponse> deliveries(@RequestParam UUID venueId) {
        return notifications.deliveries(venueId).stream().map(DeliveryResponse::from).toList();
    }

    record ChannelRequest(UUID venueId, @NotNull ChannelType type, @NotBlank String target) {
    }

    record ChannelResponse(UUID id, UUID venueId, ChannelType type, String target, Instant createdAt) {
        static ChannelResponse from(Channel c) {
            return new ChannelResponse(c.id(), c.venueId(), c.type(), c.target(), c.createdAt());
        }
    }

    record DeliveryResponse(UUID alertId, UUID venueId, String title, String severity, DeliveryStatus status,
            int channels, int attempts, String lastError, Instant receivedAt, Instant finishedAt) {
        static DeliveryResponse from(Delivery d) {
            return new DeliveryResponse(d.alertId(), d.venueId(), d.title(), d.severity(), d.status(), d.channels(),
                    d.attempts(), d.lastError(), d.receivedAt(), d.finishedAt());
        }
    }
}
