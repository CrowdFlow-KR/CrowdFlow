package ec.edu.uce.crowdflow.notification.application.port.in;

import ec.edu.uce.crowdflow.notification.domain.model.AlertNotice;
import ec.edu.uce.crowdflow.notification.domain.model.Delivery;

/** Saga step 2: an alert was created, tell the people in charge of the venue. */
public interface HandleAlertUseCase {

    Delivery handle(AlertNotice notice);
}
