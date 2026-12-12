package com.example.service;

import com.example.exception.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class LoginAttemptServiceTest {

    private final AtomicLong clock = new AtomicLong();
    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        service = new LoginAttemptService(clock::get);
    }

    private void fail(String username, String ip) {
        CustomException error = assertThrows(CustomException.class,
                () -> service.authenticate(username, ip, () -> {
                    throw new CustomException("5003", "Incorrect password");
                }));
        assertEquals("401", error.getCode());
    }

    private void blocked(String username, String ip) {
        CustomException error = assertThrows(CustomException.class,
                () -> service.authenticate(username, ip, () -> {
                    org.junit.jupiter.api.Assertions.fail("Blocked requests must not reach authentication");
                    return "token";
                }));
        assertEquals("429", error.getCode());
    }

    @Test
    void locksAccountAfterFiveFailuresAcrossAddressesAndCaseVariants() {
        for (int i = 0; i < 5; i++) {
            fail(i % 2 == 0 ? "Resident" : "resident", "ip-" + i);
        }
        blocked("RÉSIDENT", "other-ip");
        assertEquals("token", service.authenticate("other-user", "other-ip", () -> "token"));
    }

    @Test
    void allowsLoginAfterCooldown() {
        for (int i = 0; i < 5; i++) {
            fail("resident", "ip");
        }
        clock.addAndGet(Duration.ofMinutes(14).toNanos());
        blocked("resident", "ip");
        clock.addAndGet(Duration.ofMinutes(1).toNanos());
        assertEquals("token", service.authenticate("resident", "ip", () -> "token"));
    }

    @Test
    void successfulLoginClearsAccountFailures() {
        for (int i = 0; i < 4; i++) {
            fail("resident", "ip");
        }
        assertEquals("token", service.authenticate("resident", "ip", () -> "token"));
        for (int i = 0; i < 4; i++) {
            fail("resident", "ip");
        }
        assertEquals("token", service.authenticate("resident", "ip", () -> "token"));
    }

    @Test
    void limitsAddressAcrossDifferentAccounts() {
        for (int i = 0; i < 30; i++) {
            fail("resident-" + i, "ip");
        }
        blocked("new-user", "ip");
        assertEquals("token", service.authenticate("new-user", "other-ip", () -> "token"));
    }

    @Test
    void serverErrorsDoNotCountAsIncorrectPasswords() {
        for (int i = 0; i < 6; i++) {
            assertThrows(IllegalStateException.class,
                    () -> service.authenticate("resident", "ip", () -> {
                        throw new IllegalStateException("Database unavailable");
                    }));
        }
        assertEquals("token", service.authenticate("resident", "ip", () -> "token"));
    }

    @Test
    void reservesRemainingAttemptDuringConcurrentLogin() throws Exception {
        for (int i = 0; i < 4; i++) {
            fail("resident", "ip");
        }
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> running = executor.submit(() -> assertThrows(CustomException.class,
                    () -> service.authenticate("resident", "ip", () -> {
                        entered.countDown();
                        try {
                            if (!release.await(5, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("Timed out");
                            }
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException(e);
                        }
                        throw new CustomException("401", "Incorrect username or password");
                    })));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            blocked("resident", "other-ip");
            release.countDown();
            running.get(5, TimeUnit.SECONDS);
            blocked("resident", "other-ip");
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }
}
