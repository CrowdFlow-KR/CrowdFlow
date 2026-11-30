package ec.edu.uce.crowdflow.auth.application.port.in;

import ec.edu.uce.crowdflow.auth.application.port.out.TokenIssuer.AccessToken;

public interface AuthenticateUserUseCase {

    AccessToken authenticate(String email, String password);
}
