package com.example.service;

import com.example.exception.CustomException;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;

@Service
public class LoginAttemptService {

    private static final int ACCOUNT_LIMIT = 5;
    private static final int IP_LIMIT = 30;
    private static final int MAX_ENTRIES = 10000;
    private static final long WINDOW = Duration.ofMinutes(15).toNanos();
    private static final long CLEANUP_INTERVAL = Duration.ofMinutes(1).toNanos();
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");

    private final Map<String, Attempt> accounts = new HashMap<>();
    private final Map<String, Attempt> addresses = new HashMap<>();
    private final LongSupplier clock;
    private long lastCleanup;

    public LoginAttemptService() {
        this(System::nanoTime);
    }

    LoginAttemptService(LongSupplier clock) {
        this.clock = clock;
        this.lastCleanup = clock.getAsLong();
    }

    public <T> T authenticate(String username, String remoteIp, Supplier<T> action) {
        if (username == null || username.isBlank() || username.length() > 255) {
            throw new CustomException("400", "Invalid username");
        }
        String accountKey = normalize(username);
        String ipKey = remoteIp == null ? "unknown" : remoteIp;
        Ticket ticket = reserve(accountKey, ipKey);
        boolean success = false;
        boolean failed = false;

        try {
            T result = action.get();
            success = true;
            return result;
        } catch (CustomException e) {
            failed = isCredentialError(e.getCode());
            if (failed) {
                throw new CustomException("401", "Incorrect username or password");
            }
            throw e;
        } finally {
            finish(ticket, success, failed);
        }
    }

    private boolean isCredentialError(String code) {
        return "401".equals(code) || "403".equals(code) ||
                "5003".equals(code) || "5004".equals(code);
    }

    private String normalize(String username) {
        String value = Normalizer.normalize(username.strip(), Normalizer.Form.NFKD);
        return MARKS.matcher(value).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private synchronized Ticket reserve(String accountKey, String ipKey) {
        long now = clock.getAsLong();
        if (now - lastCleanup >= CLEANUP_INTERVAL ||
                accounts.size() >= MAX_ENTRIES || addresses.size() >= MAX_ENTRIES) {
            accounts.entrySet().removeIf(entry -> expired(entry.getValue(), now));
            addresses.entrySet().removeIf(entry -> expired(entry.getValue(), now));
            lastCleanup = now;
        }

        Attempt account = activeAttempt(accounts, accountKey, now);
        Attempt address = activeAttempt(addresses, ipKey, now);
        if (blocked(account, ACCOUNT_LIMIT) || blocked(address, IP_LIMIT) ||
                (account == null && accounts.size() >= MAX_ENTRIES) ||
                (address == null && addresses.size() >= MAX_ENTRIES)) {
            throw new CustomException("429", "Too many sign-in attempts. Try again later.");
        }

        if (account == null) {
            account = new Attempt(now + WINDOW);
            accounts.put(accountKey, account);
        }
        if (address == null) {
            address = new Attempt(now + WINDOW);
            addresses.put(ipKey, address);
        }
        account.inFlight++;
        address.inFlight++;
        return new Ticket(accountKey, ipKey, account, address);
    }

    private Attempt activeAttempt(Map<String, Attempt> attempts, String key, long now) {
        Attempt attempt = attempts.get(key);
        if (attempt != null && expired(attempt, now)) {
            attempts.remove(key);
            return null;
        }
        return attempt;
    }

    private boolean expired(Attempt attempt, long now) {
        return attempt.inFlight == 0 && now - attempt.expiresAt >= 0;
    }

    private boolean blocked(Attempt attempt, int limit) {
        return attempt != null && attempt.failures + attempt.inFlight >= limit;
    }

    private synchronized void finish(Ticket ticket, boolean success, boolean failed) {
        long now = clock.getAsLong();
        Attempt account = ticket.account();
        Attempt address = ticket.address();
        account.inFlight--;
        address.inFlight--;

        if (success) {
            account.failures = 0;
            account.expiresAt = now + WINDOW;
        } else if (failed) {
            recordFailure(account, ACCOUNT_LIMIT, now);
            recordFailure(address, IP_LIMIT, now);
        }

        if (account.inFlight == 0 && account.failures == 0) {
            accounts.remove(ticket.accountKey());
        }
        if (address.inFlight == 0 && address.failures == 0) {
            addresses.remove(ticket.ipKey());
        }
    }

    private void recordFailure(Attempt attempt, int limit, long now) {
        if (now - attempt.expiresAt >= 0) {
            attempt.failures = 0;
            attempt.expiresAt = now + WINDOW;
        }
        attempt.failures++;
        if (attempt.failures == limit) {
            attempt.expiresAt = now + WINDOW;
        }
    }

    private static class Attempt {
        private int failures;
        private int inFlight;
        private long expiresAt;

        private Attempt(long expiresAt) {
            this.expiresAt = expiresAt;
        }
    }

    private record Ticket(String accountKey, String ipKey, Attempt account, Attempt address) { }
}
