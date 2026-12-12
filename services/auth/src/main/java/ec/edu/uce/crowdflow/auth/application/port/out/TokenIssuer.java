package ec.edu.uce.crowdflow.auth.application.port.out;

import ec.edu.uce.crowdflow.auth.domain.model.User;

public interface TokenIssuer {

    AccessToken issue(User user);

    record AccessToken(String value, long expiresInSeconds) {
    }
}
