package com.example.utils;

import com.auth0.jwt.JWT;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.example.common.config.JwtConfig;
import com.example.entity.Account;
import com.example.service.AuthSessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Component
public class TokenUtils {

    private final JwtConfig jwtConfig;
    private final AuthSessionService sessions;

    public TokenUtils(JwtConfig jwtConfig, AuthSessionService sessions) {
        this.jwtConfig = jwtConfig;
        this.sessions = sessions;
    }

    public String createToken(String audience, String passwordHash) {
        String sessionId = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        String token = JWT.create()
                .withJWTId(sessionId)
                .withAudience(audience)
                .withExpiresAt(Date.from(expiresAt))
                .withClaim(JwtConfig.CREDENTIAL_VERSION, jwtConfig.credentialVersion(audience, passwordHash))
                .sign(jwtConfig.getAlgorithm());
        sessions.register(sessionId, audience, expiresAt);
        return token;
    }

    public DecodedJWT verifyToken(String token) {
        DecodedJWT verified = jwtConfig.getVerifier().verify(token);
        List<String> audience = verified.getAudience();
        if (verified.getExpiresAt() == null || audience == null || audience.size() != 1 ||
                !sessions.isActive(verified.getId(), audience.get(0), verified.getExpiresAt().toInstant())) {
            throw new JWTVerificationException("Invalid or expired session");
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
