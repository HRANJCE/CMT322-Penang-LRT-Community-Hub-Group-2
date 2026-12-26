package com.example.service;

import com.example.exception.CustomException;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;

/**
 * Short-lived reset credentials for the single backend instance.
 * Like AuthSessionService, all sessions expire when this process restarts.
 * Locks protect memory only; no database or SMTP calls are made under a lock.
 */
@Component
public class PasswordResetChallengeStore {

    static final int CODE_SECONDS = 300;
    static final int PROOF_SECONDS = 300;
    static final int RESEND_SECONDS = 60;
    private static final int MAX_ENTRIES = 10000;
    private static final int MAX_CODE_ATTEMPTS = 5;

    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final byte[] secret = new byte[32];
    private final Map<String, Rate> rates = new HashMap<>();
    private final Map<String, Challenge> challenges = new HashMap<>();
    private final Map<String, Proof> proofs = new HashMap<>();
    private long nextCleanup;

    public PasswordResetChallengeStore() {
        this(Clock.systemUTC());
    }

    PasswordResetChallengeStore(Clock clock) {
        this.clock = clock;
        random.nextBytes(secret);
    }

    record Identity(String role, int id, String fingerprint) {
        String key() {
            return role + ":" + id;
        }
    }

    record Issued(String challengeId, String code) {
    }

    private record Rate(long expiresAt, int count) {
    }

    private static final class Challenge {
        final Identity identity;
        final String hash;
        final long expiresAt;
        boolean sent;
        int attempts;

        Challenge(Identity identity, String hash, long expiresAt) {
            this.identity = identity;
            this.hash = hash;
            this.expiresAt = expiresAt;
        }
    }

    private record Proof(Identity identity, long expiresAt) {
    }

    synchronized void limitRequest(String role, String username, String email, String ip) {
        long now = clock.millis();
        cleanup(now);
        limit("request-ip:" + ip, 12, 3600, now);
        limit("request-account:" + digest(role + ":" + username.toLowerCase(Locale.ROOT)), 3, 3600, now);
        limit("request-email:" + digest(email.toLowerCase(Locale.ROOT)), 3, 3600, now);
    }

    synchronized Issued issue(Identity identity) {
        long now = clock.millis();
        cleanup(now);
        limit("cooldown:" + identity.key(), 1, RESEND_SECONDS, now);
        limit("send-account:" + identity.key(), 3, 3600, now);
        // Local abuse protection; this is not a guarantee of the provider's sending quota.
        limit("send-global", 250, 86400, now);
        if (challenges.size() >= MAX_ENTRIES) {
            throw new CustomException("503", "Verification service is busy");
        }

        challenges.values().removeIf(c -> c.identity.key().equals(identity.key()));
        proofs.values().removeIf(p -> p.identity().key().equals(identity.key()));

        String id = randomToken();
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1000000));
        challenges.put(id, new Challenge(identity, digest("code:" + id + ":" + code), now + CODE_SECONDS * 1000L));
        return new Issued(id, code);
    }

    synchronized void markSent(String challengeId) {
        Challenge challenge = challenges.get(challengeId);
        if (challenge != null) {
            challenge.sent = true;
        }
    }

    synchronized void discard(String challengeId) {
        challenges.remove(challengeId);
    }

    synchronized String verify(String challengeId, String code, String ip) {
        long now = clock.millis();
        cleanup(now);
        limit("verify-ip:" + ip, 30, 900, now);
        Challenge challenge = challenges.get(challengeId);
        if (challenge == null || !challenge.sent || now >= challenge.expiresAt) {
            challenges.remove(challengeId);
            throw new CustomException("400", "Invalid or expired verification code");
        }

        challenge.attempts++;
        if (!MessageDigest.isEqual(challenge.hash.getBytes(StandardCharsets.US_ASCII),
                digest("code:" + challengeId + ":" + code).getBytes(StandardCharsets.US_ASCII))) {
            if (challenge.attempts >= MAX_CODE_ATTEMPTS) {
                challenges.remove(challengeId);
                throw new CustomException("429", "Verification attempts exhausted; request a new code");
            }
            throw new CustomException("400", "Invalid or expired verification code");
        }

        challenges.remove(challengeId);
        if (proofs.size() >= MAX_ENTRIES) {
            throw new CustomException("503", "Verification service is busy");
        }
        String token = randomToken();
        proofs.put(digest("proof:" + token), new Proof(challenge.identity, now + PROOF_SECONDS * 1000L));
        return token;
    }

    synchronized Identity consume(String token) {
        long now = clock.millis();
        cleanup(now);
        Proof proof = proofs.remove(digest("proof:" + token));
        if (proof == null || now >= proof.expiresAt()) {
            throw new CustomException("400", "Invalid or expired reset session");
        }
        return proof.identity();
    }

    String fingerprint(String passwordHash, String email, String username) {
        return digest("credential:" + passwordHash + "\n" + email.toLowerCase(Locale.ROOT) + "\n" + username);
    }

    String randomToken() {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    private String digest(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Reset credential hashing failed", e);
        }
    }

    private void limit(String key, int maximum, int seconds, long now) {
        Rate rate = rates.get(key);
        if (rate == null || now >= rate.expiresAt()) {
            if (rates.size() >= MAX_ENTRIES) {
                throw new CustomException("503", "Verification service is busy");
            }
            rate = new Rate(now + seconds * 1000L, 0);
        }
        if (rate.count() >= maximum) {
            throw new CustomException("429", "Too many attempts; try again later");
        }
        rates.put(key, new Rate(rate.expiresAt(), rate.count() + 1));
    }

    private void cleanup(long now) {
        if (now >= nextCleanup || rates.size() >= MAX_ENTRIES ||
                challenges.size() >= MAX_ENTRIES || proofs.size() >= MAX_ENTRIES) {
            rates.values().removeIf(rate -> now >= rate.expiresAt());
            challenges.values().removeIf(challenge -> now >= challenge.expiresAt);
            proofs.values().removeIf(proof -> now >= proof.expiresAt());
            nextCleanup = now + 60000L;
        }
    }
}
