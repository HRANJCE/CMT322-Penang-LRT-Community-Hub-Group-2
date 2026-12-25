package com.example.service;

import com.example.exception.CustomException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class PasswordResetChallengeStoreTest {

    @Test
    void codeAndProofAreSingleUse() {
        var store = new PasswordResetChallengeStore();
        var identity = new PasswordResetChallengeStore.Identity("USER", 1, "test-fingerprint");
        var issued = store.issue(identity);
        assertTrue(issued.code().matches("[0-9]{6}"));
        assertThrows(CustomException.class, () -> store.verify(issued.challengeId(), issued.code(), "test-ip"));

        // A failed verification before SMTP acceptance must never create a proof.
        var ready = new PasswordResetChallengeStore();
        var accepted = ready.issue(identity);
        ready.markSent(accepted.challengeId());
        String id = accepted.challengeId();
        String code = accepted.code();
        String proof = ready.verify(id, code, "test-ip");
        assertThrows(CustomException.class, () -> ready.verify(id, code, "test-ip"));
        assertEquals(identity, ready.consume(proof));
        assertThrows(CustomException.class, () -> ready.consume(proof));
    }

    @Test
    void fiveWrongAttemptsInvalidateCodeAndResendIsLimited() {
        var store = new PasswordResetChallengeStore();
        var identity = new PasswordResetChallengeStore.Identity("USER", 1, "test-fingerprint");
        var issued = store.issue(identity);
        store.markSent(issued.challengeId());
        String wrong = issued.code().equals("000000") ? "000001" : "000000";
        for (int i = 0; i < 5; i++) {
            assertThrows(CustomException.class, () -> store.verify(issued.challengeId(), wrong, "test-ip"));
        }
        assertThrows(CustomException.class, () -> store.verify(issued.challengeId(), issued.code(), "test-ip"));
        assertEquals("429", assertThrows(CustomException.class, () -> store.issue(identity)).getCode());
    }

    @Test
    void codeAndProofExpire() {
        var clock = new TestClock();
        var store = new PasswordResetChallengeStore(clock);
        var identity = new PasswordResetChallengeStore.Identity("USER", 1, "test-fingerprint");
        var expired = store.issue(identity);
        store.markSent(expired.challengeId());
        clock.seconds += 301;
        assertThrows(CustomException.class, () -> store.verify(expired.challengeId(), expired.code(), "test-ip"));

        var current = store.issue(identity);
        store.markSent(current.challengeId());
        String proof = store.verify(current.challengeId(), current.code(), "test-ip");
        clock.seconds += 301;
        assertThrows(CustomException.class, () -> store.consume(proof));
    }

    private static final class TestClock extends Clock {
        long seconds = 1000;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant(), zone);
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochSecond(seconds);
        }
    }
}
