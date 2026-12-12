package ec.edu.uce.crowdflow.notification.application.port.out;

import java.util.UUID;

/** Saga replies to the alert service: notification.sent or notification.failed. */
public interface SagaReplies {

    void sent(UUID alertId, int channels);

    void failed(UUID alertId, String reason);
}
