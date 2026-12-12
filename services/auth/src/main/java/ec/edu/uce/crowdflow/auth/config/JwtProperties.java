package ec.edu.uce.crowdflow.auth.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Token settings. privateKeyPem/publicKeyPem hold an RSA key pair (PKCS#8 / X.509 PEM).
 * When they are empty a key pair is generated at startup: fine for local development,
 * but tokens become invalid on restart and cannot be shared between replicas.
 */
@ConfigurationProperties(prefix = "crowdflow.jwt")
public record JwtProperties(
        String issuer,
        String audience,
        String keyId,
        Duration accessTokenTtl,
        String privateKeyPem,
        String publicKeyPem) {
}
