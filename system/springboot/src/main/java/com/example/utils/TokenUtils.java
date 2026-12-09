package com.example.utils;

import com.auth0.jwt.JWT;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.example.common.config.JwtConfig;
import com.example.entity.Account;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

@Component
public class TokenUtils {

    private final JwtConfig jwtConfig;

    public TokenUtils(JwtConfig jwtConfig) {
        this.jwtConfig = jwtConfig;
    }

    public String createToken(String audience, String passwordHash) {
        return JWT.create()
                .withAudience(audience)
                .withExpiresAt(Date.from(Instant.now().plus(1, ChronoUnit.DAYS)))
                .withClaim(JwtConfig.CREDENTIAL_VERSION, jwtConfig.credentialVersion(audience, passwordHash))
                .sign(jwtConfig.getAlgorithm());
    }

    public DecodedJWT verifyToken(String token) {
        DecodedJWT verified = jwtConfig.getVerifier().verify(token);
        if (verified.getExpiresAt() == null) {
            throw new IllegalArgumentException("Token expiry is missing");
        }
        return verified;
    }

    public boolean matchesCredential(DecodedJWT token, String audience, String passwordHash) {
        String version = token.getClaim(JwtConfig.CREDENTIAL_VERSION).asString();
        return jwtConfig.matchesCredential(audience, passwordHash, version);
    }

    // Use the account authenticated by the interceptor, never an unverified token.
    public static Account getCurrentUser() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        HttpServletRequest request = attributes.getRequest();
        return request.getAttribute("authenticatedAccount") instanceof Account account ? account : null;
    }
}
