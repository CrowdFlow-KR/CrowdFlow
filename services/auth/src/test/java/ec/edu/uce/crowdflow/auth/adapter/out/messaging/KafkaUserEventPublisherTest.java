package ec.edu.uce.crowdflow.auth.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** user.created: topic, key, payload, timing (after commit) and failure handling. */
class KafkaUserEventPublisherTest {

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final ObjectMapper json = new ObjectMapper();
    private final KafkaUserEventPublisher publisher =
            new KafkaUserEventPublisher(kafka, json, Clock.fixed(NOW, ZoneOffset.UTC), "user.created");
    private final User ana = User.create("ana@uce.edu.ec", "hash", "Ana Pérez",
            Set.of(Role.VENUE_ADMIN, Role.EMERGENCY_OPERATOR), NOW);

    @AfterEach
    void clearTransaction() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void publishesUserCreatedKeyedByUserId() throws Exception {
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(new CompletableFuture<SendResult<String, String>>());

        publisher.userRegistered(ana);

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(eq("user.created"), eq(ana.id().toString()), payload.capture());
        JsonNode event = json.readTree(payload.getValue());
        assertThat(event.get("type").asText()).isEqualTo("USER_CREATED");
        assertThat(event.get("userId").asText()).isEqualTo(ana.id().toString());
        assertThat(event.get("email").asText()).isEqualTo("ana@uce.edu.ec");
        assertThat(event.get("fullName").asText()).isEqualTo("Ana Pérez");
        assertThat(event.get("roles")).extracting(JsonNode::asText).containsExactly("EMERGENCY_OPERATOR", "VENUE_ADMIN");
        assertThat(event.get("occurredAt").asText()).isEqualTo("2026-12-10T12:00:00Z");
        assertThat(event.get("eventId").asText()).isNotBlank();
        assertThat(event.has("passwordHash")).isFalse();
    }

    @Test
    void waitsForTheCommitInsideATransaction() {
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(new CompletableFuture<SendResult<String, String>>());
        TransactionSynchronizationManager.initSynchronization();

        publisher.userRegistered(ana);
        verify(kafka, never()).send(anyString(), anyString(), anyString());

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(kafka).send(eq("user.created"), eq(ana.id().toString()), anyString());
    }

    @Test
    void aRolledBackRegistrationIsNeverAnnounced() {
        TransactionSynchronizationManager.initSynchronization();

        publisher.userRegistered(ana);
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verify(kafka, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void aBrokerFailureDoesNotFailTheRegistration() {
        when(kafka.send(anyString(), anyString(), anyString())).thenThrow(new IllegalStateException("broker down"));
        assertThatCode(() -> publisher.userRegistered(ana)).doesNotThrowAnyException();

        doReturn(CompletableFuture.failedFuture(new IllegalStateException("timeout")))
                .when(kafka).send(anyString(), anyString(), anyString());
        assertThatCode(() -> publisher.userRegistered(ana)).doesNotThrowAnyException();
    }
}
