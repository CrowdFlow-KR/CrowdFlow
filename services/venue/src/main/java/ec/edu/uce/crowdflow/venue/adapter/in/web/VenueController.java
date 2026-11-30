package ec.edu.uce.crowdflow.venue.adapter.in.web;

import ec.edu.uce.crowdflow.venue.adapter.in.web.VenueDtos.CreateExitRequest;
import ec.edu.uce.crowdflow.venue.adapter.in.web.VenueDtos.CreateVenueRequest;
import ec.edu.uce.crowdflow.venue.adapter.in.web.VenueDtos.CreateZoneRequest;
import ec.edu.uce.crowdflow.venue.adapter.in.web.VenueDtos.ExitResponse;
import ec.edu.uce.crowdflow.venue.adapter.in.web.VenueDtos.VenueResponse;
import ec.edu.uce.crowdflow.venue.adapter.in.web.VenueDtos.ZoneResponse;
import ec.edu.uce.crowdflow.venue.application.port.in.ManageVenuesUseCase;
import ec.edu.uce.crowdflow.venue.application.port.in.QueryVenuesUseCase;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Reads are open to every authenticated role; writes are ADMIN only. */
@RestController
@RequestMapping("/api/venues")
class VenueController {

    private final ManageVenuesUseCase manage;
    private final QueryVenuesUseCase query;

    VenueController(ManageVenuesUseCase manage, QueryVenuesUseCase query) {
        this.manage = manage;
        this.query = query;
    }

    @Operation(summary = "List venues")
    @GetMapping
    List<VenueResponse> list() {
        return query.listVenues().stream().map(VenueResponse::from).toList();
    }

    @Operation(summary = "Create a venue (ADMIN)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    VenueResponse create(@Valid @RequestBody CreateVenueRequest request) {
        return VenueResponse.from(manage.createVenue(request.name(), request.address(), request.capacity()));
    }

    @Operation(summary = "Get a venue")
    @GetMapping("/{venueId}")
    VenueResponse get(@PathVariable UUID venueId) {
        return VenueResponse.from(query.getVenue(venueId));
    }

    @Operation(summary = "Delete a venue with its zones and exits (ADMIN)")
    @DeleteMapping("/{venueId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    void delete(@PathVariable UUID venueId) {
        manage.deleteVenue(venueId);
    }

    @Operation(summary = "List the zones of a venue")
    @GetMapping("/{venueId}/zones")
    List<ZoneResponse> zones(@PathVariable UUID venueId) {
        return query.listZones(venueId).stream().map(ZoneResponse::from).toList();
    }

    @Operation(summary = "Get one zone (used by camera to validate a zone)")
    @GetMapping("/{venueId}/zones/{zoneId}")
    ZoneResponse zone(@PathVariable UUID venueId, @PathVariable UUID zoneId) {
        return ZoneResponse.from(query.getZone(venueId, zoneId));
    }

    @Operation(summary = "Add a zone (ADMIN)")
    @PostMapping("/{venueId}/zones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    ZoneResponse addZone(@PathVariable UUID venueId, @Valid @RequestBody CreateZoneRequest request) {
        return ZoneResponse.from(
                manage.addZone(venueId, request.name(), request.capacity(), request.alertThresholdPercent()));
    }

    @Operation(summary = "List the exits of a venue")
    @GetMapping("/{venueId}/exits")
    List<ExitResponse> exits(@PathVariable UUID venueId) {
        return query.listExits(venueId).stream().map(ExitResponse::from).toList();
    }

    @Operation(summary = "Add an exit to a zone (ADMIN)")
    @PostMapping("/{venueId}/exits")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    ExitResponse addExit(@PathVariable UUID venueId, @Valid @RequestBody CreateExitRequest request) {
        return ExitResponse.from(manage.addExit(venueId, request.zoneId(), request.name(), request.widthCm()));
    }
}
