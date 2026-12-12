package com.example.service;

import com.example.exception.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Service
public class AuthSessionService {

    private static final long DEFAULT_IDLE_SECONDS = 1800;
    private static final int MAX_SESSIONS = 10000;
    private static final long CLEANUP_INTERVAL_SECONDS = 60;

    private final Map<String, Session> sessions = new HashMap<>();
    private final Clock clock;
    private final int maxSessions;
    private final long idleSeconds;
    private Instant nextCleanup = Instant.MIN;

    public AuthSessionService() {
        this(Clock.systemUTC(), MAX_SESSIONS, DEFAULT_IDLE_SECONDS);
    }

    @Autowired
    public AuthSessionService(@Value("${lrt.session.idle-seconds:1800}") long idleSeconds) {
        this(Clock.systemUTC(), MAX_SESSIONS, idleSeconds);
    }

    AuthSessionService(Clock clock, int maxSessions) {
        this(clock, maxSessions, DEFAULT_IDLE_SECONDS);
    }

    AuthSessionService(Clock clock, int maxSessions, long idleSeconds) {
        if (idleSeconds < 1 || idleSeconds > 86400) {
            throw new IllegalArgumentException("Invalid session idle timeout");
        }
        this.idleSeconds = idleSeconds;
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
            sessions.values().removeIf(session -> expired(session, now));
            nextCleanup = now.plusSeconds(CLEANUP_INTERVAL_SECONDS);
        }
        if (sessions.size() >= maxSessions || sessions.containsKey(sessionId)) {
            throw new CustomException("503", "Server error");
        }
        sessions.put(sessionId, new Session(identity, expiresAt, now));
    }

    public synchronized boolean isActive(String sessionId, String identity, Instant expiresAt) {
        return isActiveAt(sessionId, identity, expiresAt, clock.instant());
    }

    private boolean isActiveAt(String sessionId, String identity, Instant expiresAt, Instant now) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        Session session = sessions.get(sessionId);
        if (session == null) {
            return false;
        }
        if (expired(session, now)) {
            sessions.remove(sessionId);
            return false;
        }
        return session.identity().equals(identity) && session.expiresAt().equals(expiresAt);
    }

    public synchronized boolean touch(String sessionId, String identity, Instant expiresAt) {
        Instant now = clock.instant();
        if (!isActiveAt(sessionId, identity, expiresAt, now)) {
            return false;
        }
        sessions.put(sessionId, new Session(identity, expiresAt, now));
        return true;
    }

    public synchronized boolean revoke(String sessionId, String identity, Instant expiresAt) {
        if (!isActive(sessionId, identity, expiresAt)) {
            return false;
        }
        sessions.remove(sessionId);
        return true;
    }

    private boolean expired(Session session, Instant now) {
        return !session.expiresAt().isAfter(now) ||
                !session.lastActivity().plusSeconds(idleSeconds).isAfter(now);
    }

    private record Session(String identity, Instant expiresAt, Instant lastActivity) {
    }
}
