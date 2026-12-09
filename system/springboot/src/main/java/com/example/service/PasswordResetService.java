package com.example.service;

import com.example.entity.Admin;
import com.example.exception.CustomException;
import com.example.mapper.AdminMapper;
import com.example.mapper.StaffMapper;
import com.example.mapper.CommunityUserMapper;
import com.example.mapper.PasswordResetMapper;
import com.example.mapper.Phase5Mapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Local classroom flow: account details + short-lived one-time reset proof.
 * Email/phone alone are NOT strong ownership verification for a public deployment.
 */
@Service
public class PasswordResetService {

    @Resource
    private CommunityUserMapper users;

    @Resource
    private AdminMapper admins;

    @Resource
    private StaffMapper staff;

    @Resource
    private PasswordResetMapper resets;

    @Resource
    private CommunityUserService communityUserService;

    @Resource
    private AdminService adminService;

    @Resource
    private StaffService staffService;

    @Resource
    private Phase5Mapper audit;
    private final SecureRandom random = new SecureRandom();
    private final ConcurrentHashMap<String, Attempts> attempts = new ConcurrentHashMap<>();
    private static final long WINDOW_MS = 15 * 60 * 1000L;

    private static final class Attempts {
        long expiresAt;
        int count;

        Attempts(long expiresAt) {
            this.expiresAt = expiresAt;
        }
    }

    private String hash(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String digits(String phone) {
        return phone.replaceAll("[^0-9]", "");
    }

    private void limit(String key, int maximum) {
        long now = System.currentTimeMillis();
        // The limit is per IP AND per account, so repeatedly guessing a phone number is throttled.
        Attempts a = attempts.compute(key, (k,old) -> {
            if (old == null || now >= old.expiresAt) {
                old = new Attempts(now + WINDOW_MS);
            }
            old.count++;
            return old;
        });
        if (a.count > maximum) throw new CustomException("429", "Too many attempts; try again later");
        if (attempts.size() > 10000) attempts.entrySet().removeIf((entry) ->now >= entry.getValue().expiresAt);
    }

    @Transactional
    public String verify(Map<String, Object> body, String remoteIp) {
        String role = CommunityUserService.str(body.get("role")).toUpperCase(Locale.ROOT);
        String username = CommunityUserService.str(body.get("username"));
        String email = CommunityUserService.str(body.get("email"));
        String phone = CommunityUserService.str(body.get("phone"));
        if (!Set.of("USER", "ADMIN", "STAFF").contains(role) || username.isBlank() ||
                username.length() > 255 || email.isBlank() || email.length() > 120 ||
                phone.isBlank() || phone.length() > 32 || !email.matches("^[^@ ]+@[^@ ]+\\.[^@ ]+$") ||
                !digits(phone).matches("[0-9]{6,20}")) {
            throw new CustomException("400", "Please enter valid account details");
        }
        limit("ip:" + remoteIp, 25);
        limit("account:" + role + ":" + username.toLowerCase(Locale.ROOT), 6);
        int accountId;
        String storedEmail;
        String storedPhone;
        if ("USER".equals(role)) {
            Map<String, Object> row = users.findByUsername(username);
            if (row == null) {
                throw new CustomException("400", "Account details do not match");
            }
            accountId = ((Number)row.get("id")).intValue();
            storedEmail = CommunityUserService.str(row.get("email"));
            storedPhone = CommunityUserService.str(row.get("phone"));
        } else {
            Admin row = "STAFF".equals(role) ? staff.selectByUsername(username) : admins.selectByUsername(username);
            if (row == null || !role.equals(row.getRole())) {
                throw new CustomException("400", "Account details do not match");
            }
            accountId = row.getId();
            storedEmail = CommunityUserService.str(row.getEmail());
            storedPhone = CommunityUserService.str(row.getPhone());
        }
        // Both registered fields MUST match. Missing existing data is never treated as a match.
        if (storedEmail.isBlank() || storedPhone.isBlank() || !storedEmail.equalsIgnoreCase(email) ||
                !digits(storedPhone).equals(digits(phone))) {
            throw new CustomException("400", "Account details do not match");
        }
        if (resets.recent(role, accountId) >= 3) throw new CustomException("429",
                "Too many reset requests; try again later");
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        resets.revoke(role, accountId);
        resets.store(role, accountId, hash(token));
        return token;
    }

    @Transactional
    public void confirm(Map<String, Object> body) {
        String token = CommunityUserService.str(body.get("resetToken"));
        String password = body.get("newPassword") == null ? "" : String.valueOf(body.get("newPassword"));
        if (!token.matches("[A-Za-z0-9_-]{43}")) {
            throw new CustomException("400", "Invalid or expired reset session");
        }
        if (password.length() < 8 || password.length() > 72) {
            throw new CustomException("400", "New password must be 8-72 characters");
        }
        Map<String, Object> row = resets.valid(hash(token));
        if (row == null) {
            throw new CustomException("400", "Invalid or expired reset session");
        }
        int accountId = ((Number)row.get("accountId")).intValue();
        String role = String.valueOf(row.get("accountRole"));
        if ("USER".equals(role)) {
            communityUserService.resetPassword(accountId, password);
        } else if (Set.of("ADMIN", "STAFF").contains(role)) {
            if ("STAFF".equals(role)) {
                staffService.resetPassword(accountId, role, password);
            } else {
                adminService.resetPassword(accountId, role, password);
            }
        } else {
            throw new CustomException("400", "Invalid reset session");
        }
        if (resets.consume(((Number)row.get("id")).longValue()) != 1) {
            throw new CustomException("400", "Reset session already used");
        }
        resets.revoke(role, accountId);
        audit.audit(role, accountId, "PASSWORD_RESET", "USER".equals(role) ? "community_user" : ("STAFF".equals(role) ? "staff" : "admin"),
                accountId, null, null);
    }
}
