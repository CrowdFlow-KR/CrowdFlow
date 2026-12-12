package ec.edu.uce.crowdflow.venue.adapter.in.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.uce.crowdflow.venue.application.port.in.ManageVenuesUseCase;
import ec.edu.uce.crowdflow.venue.application.port.in.QueryVenuesUseCase;
import ec.edu.uce.crowdflow.platform.security.PlatformSecurityAutoConfiguration;
import ec.edu.uce.crowdflow.platform.web.PlatformWebAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import ec.edu.uce.crowdflow.venue.domain.exception.CapacityExceededException;
import ec.edu.uce.crowdflow.venue.domain.exception.DuplicateConnectionException;
import ec.edu.uce.crowdflow.venue.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.venue.domain.model.Connection;
import ec.edu.uce.crowdflow.venue.domain.model.Exit;
import ec.edu.uce.crowdflow.venue.domain.model.RouteCheck;
import ec.edu.uce.crowdflow.venue.domain.model.Venue;
import ec.edu.uce.crowdflow.venue.domain.model.Zone;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Web layer only: HTTP status codes, ProblemDetail bodies, role checks and CORS.
 * Use cases are mocked; the shared platform security is loaded.
 */
@WebMvcTest(VenueController.class)
@ImportAutoConfiguration({PlatformSecurityAutoConfiguration.class, PlatformWebAutoConfiguration.class})
class VenueWebTest {

    private static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;
    private static final Venue VENUE = Venue.create("Campus UCE", "Quito", 1_000, Instant.parse("2026-11-30T10:00:00Z"));

    @Autowired
    private MockMvc mvc;

    @MockBean
    private ManageVenuesUseCase manage;

    @MockBean
    private QueryVenuesUseCase query;

    @Test
    void anonymousRequestsAre401() throws Exception {
        mvc.perform(get("/api/venues")).andExpect(status().isUnauthorized());
    }

    @Test
    void everyRoleCanRead() throws Exception {
        given(query.listVenues()).willReturn(List.of(VENUE));

        for (String role : List.of("SUPER_ADMIN", "VENUE_ADMIN", "EMERGENCY_OPERATOR")) {
            mvc.perform(get("/api/venues").with(asRole(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value(VENUE.id().toString()));
        }
    }

    @Test
    void emergencyOperatorCannotConfigure() throws Exception {
        mvc.perform(post("/api/venues").with(asRole("EMERGENCY_OPERATOR")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Campus\",\"capacity\":100}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/venues/" + VENUE.id()).with(asRole("EMERGENCY_OPERATOR")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(manage);
    }

    @Test
    void venueAdminAndSuperAdminCreateVenues() throws Exception {
        given(manage.createVenue("Campus UCE", "Quito", 1_000)).willReturn(VENUE);

        for (String role : List.of("SUPER_ADMIN", "VENUE_ADMIN")) {
            mvc.perform(post("/api/venues").with(asRole(role)).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Campus UCE\",\"address\":\"Quito\",\"capacity\":1000}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.name").value("Campus UCE"));
        }
    }

    @Test
    void invalidVenueIs400Problem() throws Exception {
        mvc.perform(post("/api/venues").with(asRole("VENUE_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"capacity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON));

        verifyNoInteractions(manage);
    }

    @Test
    void unknownVenueIs404Problem() throws Exception {
        UUID id = UUID.randomUUID();
        given(query.getVenue(id)).willThrow(new NotFoundException("Venue", id));

        mvc.perform(get("/api/venues/" + id).with(asRole("EMERGENCY_OPERATOR")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Venue " + id + " not found"));
    }

    @Test
    void malformedIdIs400() throws Exception {
        mvc.perform(get("/api/venues/not-a-uuid").with(asRole("EMERGENCY_OPERATOR")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void zoneAboveVenueCapacityIs422Problem() throws Exception {
        given(manage.addZone(eq(VENUE.id()), anyString(), anyInt(), anyDouble(), anyInt()))
                .willThrow(new CapacityExceededException(1_000, 1_200));

        mvc.perform(post("/api/venues/" + VENUE.id() + "/zones").with(asRole("VENUE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"North\",\"capacity\":1200,\"areaSquareMeters\":500,\"alertThresholdPercent\":80}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("1200")));
    }

    @Test
    void zoneWithoutAreaOrBadThresholdIs400() throws Exception {
        mvc.perform(post("/api/venues/" + VENUE.id() + "/zones").with(asRole("VENUE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"North\",\"capacity\":100,\"alertThresholdPercent\":80}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/venues/" + VENUE.id() + "/zones").with(asRole("VENUE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"North\",\"capacity\":100,\"areaSquareMeters\":50,\"alertThresholdPercent\":150}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void addedZoneShowsAlertOccupancyAndMaxDensity() throws Exception {
        Zone zone = Zone.create(VENUE.id(), "North", 333, 150, 80);
        given(manage.addZone(VENUE.id(), "North", 333, 150.0, 80)).willReturn(zone);

        mvc.perform(post("/api/venues/" + VENUE.id() + "/zones").with(asRole("VENUE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"North\",\"capacity\":333,\"areaSquareMeters\":150,\"alertThresholdPercent\":80}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.alertOccupancy").value(267))
                .andExpect(jsonPath("$.maxDensity").value(2.22))
                .andExpect(jsonPath("$.areaSquareMeters").value(150.0));
    }

    @Test
    void addExitWithCapacityPerMinute() throws Exception {
        UUID zoneId = UUID.randomUUID();
        given(manage.addExit(VENUE.id(), zoneId, "Gate A", 120))
                .willReturn(Exit.create(VENUE.id(), zoneId, "Gate A", 120));

        mvc.perform(post("/api/venues/" + VENUE.id() + "/exits").with(asRole("SUPER_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"zoneId\":\"" + zoneId + "\",\"name\":\"Gate A\",\"capacityPerMinute\":120}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.capacityPerMinute").value(120));
    }

    @Test
    void connectZones() throws Exception {
        UUID from = UUID.randomUUID();
        UUID to = UUID.randomUUID();
        given(manage.connectZones(VENUE.id(), from, to, 25.0, 3.0))
                .willReturn(Connection.create(VENUE.id(), from, to, 25, 3));

        mvc.perform(post("/api/venues/" + VENUE.id() + "/connections").with(asRole("VENUE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromZoneId\":\"" + from + "\",\"toZoneId\":\"" + to
                                + "\",\"distanceMeters\":25,\"widthMeters\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fromZoneId").value(from.toString()))
                .andExpect(jsonPath("$.distanceMeters").value(25.0));
    }

    @Test
    void duplicateConnectionIs409AndSelfConnectionIs400() throws Exception {
        UUID zone = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        given(manage.connectZones(eq(VENUE.id()), eq(zone), eq(other), anyDouble(), anyDouble()))
                .willThrow(new DuplicateConnectionException(zone, other));
        given(manage.connectZones(eq(VENUE.id()), eq(zone), eq(zone), anyDouble(), anyDouble()))
                .willThrow(new IllegalArgumentException("a zone cannot be connected to itself"));

        mvc.perform(post("/api/venues/" + VENUE.id() + "/connections").with(asRole("VENUE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromZoneId\":\"" + zone + "\",\"toZoneId\":\"" + other
                                + "\",\"distanceMeters\":25,\"widthMeters\":3}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/venues/" + VENUE.id() + "/connections").with(asRole("VENUE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromZoneId\":\"" + zone + "\",\"toZoneId\":\"" + zone
                                + "\",\"distanceMeters\":25,\"widthMeters\":3}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("itself")));
    }

    @Test
    void routeCheckListsZonesWithoutExit() throws Exception {
        UUID trapped = UUID.randomUUID();
        given(query.checkRoutes(VENUE.id())).willReturn(new RouteCheck(List.of(trapped)));

        mvc.perform(get("/api/venues/" + VENUE.id() + "/route-check").with(asRole("EMERGENCY_OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.zonesWithoutExit[0]").value(trapped.toString()));
    }

    @Test
    void adminDeletesVenueAndUnknownVenueIs404() throws Exception {
        mvc.perform(delete("/api/venues/" + VENUE.id()).with(asRole("VENUE_ADMIN"))).andExpect(status().isNoContent());

        UUID id = UUID.randomUUID();
        willThrow(new NotFoundException("Venue", id)).given(manage).deleteVenue(id);
        mvc.perform(delete("/api/venues/" + id).with(asRole("VENUE_ADMIN"))).andExpect(status().isNotFound());
    }

    @Test
    void corsAllowsTheAppsAndRejectsOtherOrigins() throws Exception {
        mvc.perform(options("/api/venues")
                        .header(HttpHeaders.ORIGIN, "capacitor://localhost")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "capacitor://localhost"));
        mvc.perform(options("/api/venues")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(manage, query);
        given(query.listVenues()).willReturn(List.of());
        mvc.perform(get("/api/venues").with(asRole("VENUE_ADMIN")).header(HttpHeaders.ORIGIN, "http://localhost:5173"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }

    private static RequestPostProcessor asRole(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
