package ec.edu.uce.crowdflow.alert.application.port.out;

import ec.edu.uce.crowdflow.alert.domain.model.Alert;

/** Publishes alert.created: the first step of the alert saga. */
public interface AlertEvents {

    void alertCreated(Alert alert);
}
