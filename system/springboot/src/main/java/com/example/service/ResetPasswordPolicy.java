package com.example.service;

import com.example.exception.CustomException;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Password format for the email-verified reset flow only.
 * Registration and ordinary password changes keep their existing rules.
 */
final class ResetPasswordPolicy {

    // Letters, combining marks, numbers, punctuation and symbols are allowed.
    // Spaces, control characters and invisible formatting characters are not passwords.
    private static final Pattern ALLOWED_PASSWORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}\\p{P}\\p{S}]{6,72}");

    private ResetPasswordPolicy() {
    }

    static void validate(String password) {
        if (password == null || password.getBytes(StandardCharsets.UTF_8).length > 72
                || !ALLOWED_PASSWORD.matcher(password).matches()) {
            throw new CustomException("422", "New password must contain at least 6 characters, no spaces, and at most 72 UTF-8 bytes");
        }
    }
}
