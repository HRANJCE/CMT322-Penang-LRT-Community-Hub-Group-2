package com.example.service;

import com.example.exception.CustomException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Service
public class AuthSessionService {

    private static final int MAX_SESSIONS = 10000;
    private static final long CLEANUP_INTERVAL_SECONDS = 60;

    private final Map<String, Session> sessions = new HashMap<>();
    private final Clock clock;
    private final int maxSessions;
    private Instant nextCleanup = Instant.MIN;

    public AuthSessionService() {
        this(Clock.systemUTC(), MAX_SESSIONS);
    }

    AuthSessionService(Clock clock, int maxSessions) {
        this.clock = clock;
        this.maxSessions = maxSessions;
    }

    public synchronized void register(String sessionId, String identity, Instant expiresAt) {
        Instant now = clock.instant();
        if (sessionId == null || sessionId.isBlank() || identity == null || identity.isBlank() ||
                expiresAt == null || !expiresAt.isAfter(now)) {
            throw new IllegalArgumentException("Invalid session");
        }
        if (!now.isBefore(nextCleanup) || sessions.size() >= maxSessions) {
            sessions.values().removeIf(session -> !session.expiresAt().isAfter(now));
            nextCleanup = now.plusSeconds(CLEANUP_INTERVAL_SECONDS);
        }
        if (sessions.size() >= maxSessions || sessions.containsKey(sessionId)) {
            throw new CustomException("503", "Server error");
        }
        sessions.put(sessionId, new Session(identity, expiresAt));
    }

    public synchronized boolean isActive(String sessionId, String identity, Instant expiresAt) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        Session session = sessions.get(sessionId);
        if (session == null) {
            return false;
        }
        if (!session.expiresAt().isAfter(clock.instant())) {
            sessions.remove(sessionId);
            return false;
        }
        return session.identity().equals(identity) && session.expiresAt().equals(expiresAt);
    }

    private record Session(String identity, Instant expiresAt) {
    }
}
