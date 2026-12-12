package com.example.service;

import com.example.exception.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AuthSessionServiceTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
    private AuthSessionService sessions;

    @BeforeEach
    void setUp() {
        sessions = new AuthSessionService(new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return Clock.fixed(now.get(), zone);
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        }, 2);
    }

    @Test
    void registeredSessionMatchesIdentityAndExpiry() {
        Instant expiry = now.get().plusSeconds(60);
        sessions.register("first", "7-USER", expiry);
        assertTrue(sessions.isActive("first", "7-USER", expiry));
        assertFalse(sessions.isActive("first", "7-ADMIN", expiry));
        assertFalse(sessions.isActive("first", "7-USER", expiry.plusSeconds(1)));
    }

    @Test
    void unregisteredAndMissingIdsAreRejected() {
        Instant expiry = now.get().plusSeconds(60);
        assertFalse(sessions.isActive("unknown", "7-USER", expiry));
        assertFalse(sessions.isActive(null, "7-USER", expiry));
        assertFalse(sessions.isActive("", "7-USER", expiry));
    }

    @Test
    void sessionsForTheSameAccountRemainIndependent() {
        Instant expiry = now.get().plusSeconds(60);
        sessions.register("first", "7-USER", expiry);
        sessions.register("second", "7-USER", expiry);
        assertTrue(sessions.isActive("first", "7-USER", expiry));
        assertTrue(sessions.isActive("second", "7-USER", expiry));
    }

    @Test
    void expiredSessionsAreRejectedAtTheBoundary() {
        Instant expiry = now.get().plusSeconds(60);
        sessions.register("first", "7-USER", expiry);
        now.set(expiry.minusSeconds(1));
        assertTrue(sessions.isActive("first", "7-USER", expiry));
        now.set(expiry);
        assertFalse(sessions.isActive("first", "7-USER", expiry));
    }

    @Test
    void capacityDoesNotEvictActiveSessionsAndExpiredEntriesAreReclaimed() {
        Instant expiry = now.get().plusSeconds(60);
        sessions.register("first", "7-USER", expiry);
        sessions.register("second", "8-STAFF", expiry.plusSeconds(60));
        assertEquals("503", assertThrows(CustomException.class,
                () -> sessions.register("third", "9-ADMIN", expiry)).getCode());
        assertTrue(sessions.isActive("first", "7-USER", expiry));
        now.set(expiry);
        sessions.register("third", "9-ADMIN", expiry.plusSeconds(60));
        assertTrue(sessions.isActive("second", "8-STAFF", expiry.plusSeconds(60)));
        assertTrue(sessions.isActive("third", "9-ADMIN", expiry.plusSeconds(60)));
    }

    @Test
    void duplicateSessionIdCannotReplaceExistingSession() {
        Instant expiry = now.get().plusSeconds(60);
        sessions.register("first", "7-USER", expiry);
        assertThrows(CustomException.class, () -> sessions.register("first", "8-ADMIN", expiry));
        assertTrue(sessions.isActive("first", "7-USER", expiry));
        assertFalse(sessions.isActive("first", "8-ADMIN", expiry));
    }

    @Test
    void invalidSessionCannotBeRegistered() {
        assertThrows(IllegalArgumentException.class, () -> sessions.register("first", "7-USER", now.get()));
        assertThrows(IllegalArgumentException.class, () -> sessions.register(null, "7-USER", now.get().plusSeconds(60)));
        assertThrows(IllegalArgumentException.class, () -> sessions.register("first", "", now.get().plusSeconds(60)));
    }
}
