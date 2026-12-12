package ec.edu.uce.crowdflow.notification.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.uce.crowdflow.notification.application.port.in.ChannelsUseCase;
import ec.edu.uce.crowdflow.notification.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.notification.domain.model.AlertNotice;
import ec.edu.uce.crowdflow.notification.domain.model.Channel;
import ec.edu.uce.crowdflow.notification.domain.model.ChannelType;
import ec.edu.uce.crowdflow.notification.domain.model.Delivery;
import ec.edu.uce.crowdflow.platform.security.PlatformSecurityAutoConfiguration;
import ec.edu.uce.crowdflow.platform.web.PlatformWebAutoConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(NotificationController.class)
@ImportAutoConfiguration({PlatformSecurityAutoConfiguration.class, PlatformWebAutoConfiguration.class})
class NotificationWebTest {

    private static final UUID VENUE = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final String EMAIL = "{\"venueId\":\"" + VENUE + "\",\"type\":\"EMAIL\",\"target\":\"chief@venue.ec\"}";

    @Autowired
    private MockMvc mvc;

    @MockBean
    private ChannelsUseCase notifications;

    private static RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void anAdminAddsAndRemovesChannels() throws Exception {
        Channel channel = Channel.create(VENUE, ChannelType.EMAIL, "chief@venue.ec", NOW);
        given(notifications.addChannel(VENUE, ChannelType.EMAIL, "chief@venue.ec")).willReturn(channel);

        mvc.perform(post("/api/notifications/channels").with(role("VENUE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(EMAIL))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.target").value("chief@venue.ec"));
        mvc.perform(delete("/api/notifications/channels/" + channel.id()).with(role("SUPER_ADMIN")))
                .andExpect(status().isNoContent());
    }

    @Test
    void operatorsReadButCannotConfigure() throws Exception {
        AlertNotice notice = new AlertNotice(UUID.randomUUID(), VENUE, "Stage", "WARNING", "Zone Stage is busy");
        given(notifications.channels(VENUE)).willReturn(List.of());
        given(notifications.deliveries(VENUE)).willReturn(List.of(Delivery.received(notice, NOW).sent(1, 1, NOW)));

        mvc.perform(get("/api/notifications/channels").param("venueId", VENUE.toString()).with(role("EMERGENCY_OPERATOR")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/notifications/deliveries").param("venueId", VENUE.toString()).with(role("EMERGENCY_OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("SENT"));
        mvc.perform(post("/api/notifications/channels").with(role("EMERGENCY_OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(EMAIL))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/notifications/deliveries").param("venueId", VENUE.toString()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void errorsAreProblemDetails() throws Exception {
        UUID missing = UUID.randomUUID();
        willThrow(new NotFoundException("Channel not found")).given(notifications).removeChannel(missing);
        given(notifications.addChannel(any(), any(), anyString())).willThrow(new DataIntegrityViolationException("dup"));

        mvc.perform(delete("/api/notifications/channels/" + missing).with(role("SUPER_ADMIN")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/notifications/channels").with(role("SUPER_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(EMAIL))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/notifications/channels").with(role("SUPER_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"EMAIL\"}"))
                .andExpect(status().isBadRequest());
    }
}
