package ec.edu.uce.crowdflow.venue.adapter.in.web;

import ec.edu.uce.crowdflow.venue.domain.model.Connection;
import ec.edu.uce.crowdflow.venue.domain.model.Exit;
import ec.edu.uce.crowdflow.venue.domain.model.RouteCheck;
import ec.edu.uce.crowdflow.venue.domain.model.Venue;
import ec.edu.uce.crowdflow.venue.domain.model.Zone;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

final class VenueDtos {

    private VenueDtos() {
    }

    record CreateVenueRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 250) String address,
            @Positive int capacity) {
    }

    record VenueResponse(UUID id, String name, String address, int capacity, Instant createdAt) {
        static VenueResponse from(Venue v) {
            return new VenueResponse(v.id(), v.name(), v.address(), v.capacity(), v.createdAt());
        }
    }

    record CreateZoneRequest(
            @NotBlank @Size(max = 120) String name,
            @Positive int capacity,
            @Positive double areaSquareMeters,
            @Min(1) @Max(100) int alertThresholdPercent) {
    }

    record ZoneResponse(UUID id, UUID venueId, String name, int capacity, double areaSquareMeters,
            int alertThresholdPercent, int alertOccupancy, double maxDensity) {
        static ZoneResponse from(Zone z) {
            return new ZoneResponse(z.id(), z.venueId(), z.name(), z.capacity(), z.areaSquareMeters(),
                    z.alertThresholdPercent(), z.alertOccupancy(), Math.round(z.maxDensity() * 100) / 100.0);
        }
    }

    record CreateExitRequest(
            @NotNull UUID zoneId,
            @NotBlank @Size(max = 120) String name,
            @Positive int capacityPerMinute) {
    }

    record ExitResponse(UUID id, UUID venueId, UUID zoneId, String name, int capacityPerMinute) {
        static ExitResponse from(Exit e) {
            return new ExitResponse(e.id(), e.venueId(), e.zoneId(), e.name(), e.capacityPerMinute());
        }
    }

    record CreateConnectionRequest(
            @NotNull UUID fromZoneId,
            @NotNull UUID toZoneId,
            @Positive double distanceMeters,
            @Positive double widthMeters) {
    }

    record ConnectionResponse(UUID id, UUID venueId, UUID fromZoneId, UUID toZoneId, double distanceMeters,
            double widthMeters) {
        static ConnectionResponse from(Connection c) {
            return new ConnectionResponse(c.id(), c.venueId(), c.fromZoneId(), c.toZoneId(), c.distanceMeters(),
                    c.widthMeters());
        }
    }

    record RouteCheckResponse(boolean valid, List<UUID> zonesWithoutExit) {
        static RouteCheckResponse from(RouteCheck check) {
            return new RouteCheckResponse(check.valid(), check.zonesWithoutExit());
        }
    }
}
