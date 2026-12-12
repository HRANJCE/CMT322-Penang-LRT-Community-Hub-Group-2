package com.example.common.config;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.example.utils.JwtSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;

@Component
public class JwtConfig {

    public static final String CREDENTIAL_VERSION = "credentialVersion";

    private final JwtSecret secret;
    private final Algorithm algorithm;
    private final JWTVerifier verifier;

    public JwtConfig(@Value("${JWT_SECRET:}") String configuredSecret,
                     @Value("${lrt.jwt.secret-file:${user.home}/.lrt-community-hub/jwt-secret}") String secretFile)
            throws IOException {
        secret = JwtSecret.load(configuredSecret, Path.of(secretFile));
        algorithm = Algorithm.HMAC256(secret.signingKey());
        verifier = JWT.require(algorithm)
                .withClaimPresence("exp")
                .withClaimPresence("jti")
                .withClaimPresence(CREDENTIAL_VERSION)
                .build();
    }

    public Algorithm getAlgorithm() {
        return algorithm;
    }

    public JWTVerifier getVerifier() {
        return verifier;
    }

    public String credentialVersion(String audience, String passwordHash) {
        return secret.credentialVersion(audience, passwordHash);
    }

    public boolean matchesCredential(String audience, String passwordHash, String version) {
        return secret.matchesCredential(audience, passwordHash, version);
    }
}
