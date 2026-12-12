package ec.edu.uce.crowdflow.auth.application.port.out;

import ec.edu.uce.crowdflow.auth.domain.model.User;

/**
 * Announces changes of users to the rest of the platform (n8n onboarding workflow).
 * Best effort: a failure to publish never undoes or fails the change itself.
 */
public interface UserEventPublisher {

    /** Called once the user is saved; implementations publish after the transaction commits. */
    void userRegistered(User user);
}
