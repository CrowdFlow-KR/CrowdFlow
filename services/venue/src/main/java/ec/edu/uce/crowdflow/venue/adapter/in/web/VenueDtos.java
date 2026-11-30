package ec.edu.uce.crowdflow.venue.adapter.in.web;

import ec.edu.uce.crowdflow.venue.domain.model.Exit;
import ec.edu.uce.crowdflow.venue.domain.model.Venue;
import ec.edu.uce.crowdflow.venue.domain.model.Zone;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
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
            @Min(1) @Max(100) int alertThresholdPercent) {
    }

    record ZoneResponse(UUID id, UUID venueId, String name, int capacity, int alertThresholdPercent,
            int alertOccupancy) {
        static ZoneResponse from(Zone z) {
            return new ZoneResponse(z.id(), z.venueId(), z.name(), z.capacity(), z.alertThresholdPercent(),
                    z.alertOccupancy());
        }
    }

    record CreateExitRequest(
            @NotNull UUID zoneId,
            @NotBlank @Size(max = 120) String name,
            @Positive int widthCm) {
    }

    record ExitResponse(UUID id, UUID venueId, UUID zoneId, String name, int widthCm) {
        static ExitResponse from(Exit e) {
            return new ExitResponse(e.id(), e.venueId(), e.zoneId(), e.name(), e.widthCm());
        }
    }
}
