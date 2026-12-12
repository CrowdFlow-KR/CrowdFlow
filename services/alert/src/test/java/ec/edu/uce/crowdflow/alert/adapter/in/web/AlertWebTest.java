package ec.edu.uce.crowdflow.alert.adapter.in.web;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.uce.crowdflow.alert.application.port.in.AlertsUseCase;
import ec.edu.uce.crowdflow.alert.application.port.in.RaiseOccupancyAlertUseCase;
import ec.edu.uce.crowdflow.alert.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.alert.domain.exception.VenueUnavailableException;
import ec.edu.uce.crowdflow.alert.domain.model.Alert;
import ec.edu.uce.crowdflow.alert.domain.model.Severity;
import ec.edu.uce.crowdflow.alert.domain.model.ZoneCapacity;
import ec.edu.uce.crowdflow.platform.security.PlatformSecurityAutoConfiguration;
import ec.edu.uce.crowdflow.platform.web.PlatformWebAutoConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Web layer only: status codes, problem details and role checks. Use cases are mocked. */
@WebMvcTest(AlertController.class)
@ImportAutoConfiguration({PlatformSecurityAutoConfiguration.class, PlatformWebAutoConfiguration.class})
class AlertWebTest {

    private static final UUID VENUE = UUID.randomUUID();
    private static final ZoneCapacity ZONE = new ZoneCapacity(VENUE, UUID.randomUUID(), "Stage", 100, 80);
    private static final Alert ALERT = Alert.open(ZONE, Severity.WARNING, 85, Instant.parse("2026-12-11T10:00:00Z"));

    @Autowired
    private MockMvc mvc;

    @MockBean
    private AlertsUseCase alerts;

    @MockBean
    private RaiseOccupancyAlertUseCase raise;

    private static RequestPostProcessor role(String role) {
        return jwt().jwt(t -> t.claim("email", "op@crowdflow.dev")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static String occupancy(int count) {
        return "{\"venueId\":\"" + VENUE + "\",\"zoneId\":\"" + ZONE.zoneId() + "\",\"occupancy\":" + count + "}";
    }

    @Test
    void aCountOverTheThresholdAnswers201WithTheAlert() throws Exception {
        given(raise.reportOccupancy(VENUE, ZONE.zoneId(), 85)).willReturn(Optional.of(ALERT));

        mvc.perform(post("/api/alerts/occupancy").with(role("EMERGENCY_OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(occupancy(85)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.severity").value("WARNING"))
                .andExpect(jsonPath("$.notificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.message").value("Zone Stage has 85 of 100 people (WARNING)"));
    }

    @Test
    void aCountUnderTheThresholdAnswers204() throws Exception {
        given(raise.reportOccupancy(VENUE, ZONE.zoneId(), 10)).willReturn(Optional.empty());

        mvc.perform(post("/api/alerts/occupancy").with(role("VENUE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(occupancy(10)))
                .andExpect(status().isNoContent());
    }

    @Test
    void invalidBodiesAndMissingTokensAreRejected() throws Exception {
        mvc.perform(post("/api/alerts/occupancy").with(role("EMERGENCY_OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(occupancy(-1)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(post("/api/alerts/occupancy").contentType(MediaType.APPLICATION_JSON).content(occupancy(85)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/alerts/occupancy").with(role("VIEWER"))
                        .contentType(MediaType.APPLICATION_JSON).content(occupancy(85)))
                .andExpect(status().isForbidden());
    }

    @Test
    void anOperatorListsAcknowledgesAndResolves() throws Exception {
        given(alerts.list(VENUE, true)).willReturn(List.of(ALERT));
        given(alerts.acknowledge(eq(ALERT.id()), eq("op@crowdflow.dev")))
                .willReturn(ALERT.acknowledge("op@crowdflow.dev", Instant.parse("2026-12-11T10:01:00Z")));
        given(alerts.resolve(ALERT.id())).willReturn(ALERT.resolve(Instant.parse("2026-12-11T10:02:00Z")));

        mvc.perform(get("/api/alerts").param("venueId", VENUE.toString()).with(role("EMERGENCY_OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].zoneName").value("Stage"));
        mvc.perform(post("/api/alerts/" + ALERT.id() + "/acknowledge").with(role("EMERGENCY_OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acknowledgedBy").value("op@crowdflow.dev"));
        mvc.perform(post("/api/alerts/" + ALERT.id() + "/resolve").with(role("EMERGENCY_OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    @Test
    void errorsAreProblemDetails() throws Exception {
        UUID missing = UUID.randomUUID();
        given(alerts.get(missing)).willThrow(new NotFoundException("Alert " + missing + " not found"));
        given(alerts.resolve(ALERT.id())).willThrow(new IllegalStateException("already resolved"));
        given(raise.reportOccupancy(VENUE, ZONE.zoneId(), 90))
                .willThrow(new VenueUnavailableException("venue down", new RuntimeException()));

        mvc.perform(get("/api/alerts/" + missing).with(role("VIEWER"))).andExpect(status().isNotFound());
        mvc.perform(post("/api/alerts/" + ALERT.id() + "/resolve").with(role("VIEWER"))).andExpect(status().isConflict());
        mvc.perform(post("/api/alerts/occupancy").with(role("SUPER_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(occupancy(90)))
                .andExpect(status().isServiceUnavailable());
    }
}
