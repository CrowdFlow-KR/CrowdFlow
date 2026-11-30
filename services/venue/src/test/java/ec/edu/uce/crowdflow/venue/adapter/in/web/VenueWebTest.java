package ec.edu.uce.crowdflow.venue.adapter.in.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.uce.crowdflow.venue.application.port.in.ManageVenuesUseCase;
import ec.edu.uce.crowdflow.venue.application.port.in.QueryVenuesUseCase;
import ec.edu.uce.crowdflow.venue.config.SecurityConfig;
import ec.edu.uce.crowdflow.venue.domain.exception.CapacityExceededException;
import ec.edu.uce.crowdflow.venue.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.venue.domain.model.Exit;
import ec.edu.uce.crowdflow.venue.domain.model.Venue;
import ec.edu.uce.crowdflow.venue.domain.model.Zone;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Web layer only: HTTP status codes, ProblemDetail bodies and role checks.
 * Use cases are mocked; the real SecurityConfig is loaded.
 */
@WebMvcTest(VenueController.class)
@Import(SecurityConfig.class)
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
    void viewerCanRead() throws Exception {
        given(query.listVenues()).willReturn(List.of(VENUE));

        mvc.perform(get("/api/venues").with(asRole("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(VENUE.id().toString()))
                .andExpect(jsonPath("$[0].capacity").value(1_000));
    }

    @Test
    void viewerCannotWrite() throws Exception {
        mvc.perform(post("/api/venues").with(asRole("VIEWER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Campus\",\"capacity\":100}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/venues/" + VENUE.id()).with(asRole("OPERATOR")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(manage);
    }

    @Test
    void adminCreatesVenue() throws Exception {
        given(manage.createVenue("Campus UCE", "Quito", 1_000)).willReturn(VENUE);

        mvc.perform(post("/api/venues").with(asRole("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Campus UCE\",\"address\":\"Quito\",\"capacity\":1000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(VENUE.id().toString()))
                .andExpect(jsonPath("$.name").value("Campus UCE"));
    }

    @Test
    void invalidVenueIs400Problem() throws Exception {
        mvc.perform(post("/api/venues").with(asRole("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"capacity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(manage);
    }

    @Test
    void unknownVenueIs404Problem() throws Exception {
        UUID id = UUID.randomUUID();
        given(query.getVenue(id)).willThrow(new NotFoundException("Venue", id));

        mvc.perform(get("/api/venues/" + id).with(asRole("VIEWER")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Venue " + id + " not found"));
    }

    @Test
    void malformedIdIs400() throws Exception {
        mvc.perform(get("/api/venues/not-a-uuid").with(asRole("VIEWER"))).andExpect(status().isBadRequest());
    }

    @Test
    void zoneAboveVenueCapacityIs422Problem() throws Exception {
        given(manage.addZone(eq(VENUE.id()), anyString(), anyInt(), anyInt()))
                .willThrow(new CapacityExceededException(1_000, 1_200));

        mvc.perform(post("/api/venues/" + VENUE.id() + "/zones").with(asRole("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"North\",\"capacity\":1200,\"alertThresholdPercent\":80}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(containsString("1200")));
    }

    @Test
    void zoneThresholdOutOfRangeIs400() throws Exception {
        mvc.perform(post("/api/venues/" + VENUE.id() + "/zones").with(asRole("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"North\",\"capacity\":100,\"alertThresholdPercent\":150}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminAddsZoneAndResponseIncludesAlertOccupancy() throws Exception {
        Zone zone = Zone.create(VENUE.id(), "North", 333, 80);
        given(manage.addZone(VENUE.id(), "North", 333, 80)).willReturn(zone);

        mvc.perform(post("/api/venues/" + VENUE.id() + "/zones").with(asRole("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"North\",\"capacity\":333,\"alertThresholdPercent\":80}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.alertOccupancy").value(267));
    }

    @Test
    void adminAddsExit() throws Exception {
        UUID zoneId = UUID.randomUUID();
        given(manage.addExit(VENUE.id(), zoneId, "Gate A", 180))
                .willReturn(Exit.create(VENUE.id(), zoneId, "Gate A", 180));

        mvc.perform(post("/api/venues/" + VENUE.id() + "/exits").with(asRole("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"zoneId\":\"" + zoneId + "\",\"name\":\"Gate A\",\"widthCm\":180}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.zoneId").value(zoneId.toString()));
    }

    @Test
    void adminDeletesVenue() throws Exception {
        mvc.perform(delete("/api/venues/" + VENUE.id()).with(asRole("ADMIN"))).andExpect(status().isNoContent());
    }

    @Test
    void deletingUnknownVenueIs404() throws Exception {
        UUID id = UUID.randomUUID();
        willThrow(new NotFoundException("Venue", id)).given(manage).deleteVenue(any());

        mvc.perform(delete("/api/venues/" + id).with(asRole("ADMIN"))).andExpect(status().isNotFound());
    }

    private static RequestPostProcessor asRole(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
