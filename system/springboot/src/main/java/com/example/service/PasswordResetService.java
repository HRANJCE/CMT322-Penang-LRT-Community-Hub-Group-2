package com.example.service;

import com.example.entity.Admin;
import com.example.exception.CustomException;
import com.example.mapper.AdminMapper;
import com.example.mapper.StaffMapper;
import com.example.mapper.CommunityUserMapper;
import com.example.mapper.Phase5Mapper;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    @Resource
    private CommunityUserMapper users;

    @Resource
    private AdminMapper admins;

    @Resource
    private StaffMapper staff;

    @Resource
    private CommunityUserService communityUserService;

    @Resource
    private AdminService adminService;

    @Resource
    private StaffService staffService;

    @Resource
    private Phase5Mapper audit;

    @Resource
    private VerificationMailService mail;

    @Resource
    private PasswordResetChallengeStore challenges;

    private record AccountDetails(int id, String role, String email, String phone, String passwordHash) {
    }

    private String digits(String phone) {
        return phone.replaceAll("[^0-9]", "");
    }

    private boolean validEmail(String email) {
        return email.length() <= 120 && email.matches("^[^@\\s,;<>]+@[^@\\s,;<>]+\\.[^@\\s,;<>]+$");
    }

    private PasswordResetChallengeStore.Identity identity(AccountDetails account) {
        return new PasswordResetChallengeStore.Identity(account.role(), account.id(),
                challenges.fingerprint(account.passwordHash(), account.email(), digits(account.phone())));
    }

    // No database transaction is held while waiting for the SMTP server.
    public Map<String, Object> sendCode(Map<String, Object> body, String remoteIp) {
        String role = CommunityUserService.str(body.get("role")).toUpperCase(Locale.ROOT);
        String username = CommunityUserService.str(body.get("username"));
        String email = CommunityUserService.str(body.get("email"));
        String phone = CommunityUserService.str(body.get("phone"));

        if (!Set.of("USER", "ADMIN", "STAFF").contains(role) || username.isBlank() ||
                username.length() > 255 || !validEmail(email) || phone.length() > 32 ||
                !digits(phone).matches("[0-9]{6,20}")) {
            throw new CustomException("400", "Please enter valid account details");
        }

        mail.requireConfigured();
        try {
            challenges.limitRequest(role, username, email, remoteIp);
        } catch (CustomException e) {
            log.info("Password reset send skipped: request limit reached");
            throw e;
        }

        AccountDetails account = findByUsername(role, username);
        // A mismatched account returns the same response shape and never sends to user-provided addresses.
        if (account == null || !validEmail(account.email()) || !account.email().equalsIgnoreCase(email) ||
                !digits(account.phone()).equals(digits(phone)) || account.passwordHash().isBlank()) {
            // Keep the public response generic, but make local diagnostics unambiguous.
            log.info("Password reset send skipped: submitted account details did not match");
            return response(challenges.randomToken());
        }

        PasswordResetChallengeStore.Issued issued;
        try {
            issued = challenges.issue(identity(account));
        } catch (CustomException e) {
            log.info("Password reset send skipped: resend cooldown or send limit reached");
            throw e;
        }
        try {
            mail.sendPasswordResetCode(account.email(), issued.code());
            challenges.markSent(issued.challengeId());
            log.info("Password reset email accepted by SMTP server; delivery not yet confirmed");
            return response(issued.challengeId());
        } catch (RuntimeException e) {
            challenges.discard(issued.challengeId());
            throw e;
        }
    }

    private Map<String, Object> response(String challengeId) {
        return Map.of("challengeId", challengeId, "expiresInSeconds", PasswordResetChallengeStore.CODE_SECONDS,
                "resendAfterSeconds", PasswordResetChallengeStore.RESEND_SECONDS);
    }

    public String verify(Map<String, Object> body, String remoteIp) {
        String challengeId = CommunityUserService.str(body.get("challengeId"));
        String code = CommunityUserService.str(body.get("code"));

        // The old account-details-only endpoint is no longer sufficient to obtain a reset token.
        if (!challengeId.matches("[A-Za-z0-9_-]{43}") || !code.matches("[0-9]{6}")) {
            throw new CustomException("400", "Enter a valid six-digit verification code");
        }
        return challenges.verify(challengeId, code, remoteIp);
    }

    @Transactional
    public void confirm(Map<String, Object> body) {
        String token = CommunityUserService.str(body.get("resetToken"));
        String password = body.get("newPassword") instanceof String value ? value : null;

        if (!token.matches("[A-Za-z0-9_-]{43}")) {
            throw new CustomException("400", "Invalid or expired reset session");
        }
        // Validate before consuming the proof so a format mistake does not require another email.
        ResetPasswordPolicy.validate(password);

        // Consume before updating, so concurrent submissions cannot both change a password.
        PasswordResetChallengeStore.Identity proof = challenges.consume(token);
        String role = proof.role();
        int accountId = proof.id();

        // Re-read under a row lock: a changed password/email/phone invalidates the proof.
        AccountDetails account = findByIdForUpdate(role, accountId);
        if (account == null || !identity(account).equals(proof)) {
            throw new CustomException("400", "Invalid or expired reset session");
        }

        if ("USER".equals(role)) {
            communityUserService.resetPassword(accountId, password);
        } else if ("STAFF".equals(role)) {
            staffService.resetPassword(accountId, role, password);
        } else if ("ADMIN".equals(role)) {
            adminService.resetPassword(accountId, role, password);
        } else {
            throw new CustomException("400", "Invalid reset session");
        }

        audit.audit(role, accountId, "PASSWORD_RESET", "USER".equals(role) ? "community_user" :
                ("STAFF".equals(role) ? "staff" : "admin"), accountId, null, null);
    }

    private AccountDetails findByUsername(String role, String username) {
        if ("USER".equals(role)) {
            return fromUser(users.findByUsername(username));
        }
        return fromAdmin(role, "STAFF".equals(role) ? staff.selectByUsername(username) : admins.selectByUsername(username));
    }

    private AccountDetails findByIdForUpdate(String role, int id) {
        if ("USER".equals(role)) {
            return fromUser(users.findByIdForUpdate(id));
        }
        return fromAdmin(role, "STAFF".equals(role) ? staff.selectByIdForUpdate(id) : admins.selectByIdForUpdate(id));
    }

    private AccountDetails fromUser(Map<String, Object> row) {
        if (row == null || !"USER".equals(row.get("role"))) {
            return null;
        }
        return new AccountDetails(((Number) row.get("id")).intValue(), "USER",
                CommunityUserService.str(row.get("email")), CommunityUserService.str(row.get("phone")),
                CommunityUserService.str(row.get("password")));
    }

    private AccountDetails fromAdmin(String role, Admin row) {
        if (row == null || !role.equals(row.getRole())) {
            return null;
        }
        return new AccountDetails(row.getId(), role, CommunityUserService.str(row.getEmail()),
                CommunityUserService.str(row.getPhone()), CommunityUserService.str(row.getPassword()));
    }
}
