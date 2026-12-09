package com.example.utils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

public final class JwtSecret {

    private final byte[] signingKey;
    private final byte[] credentialKey;

    private JwtSecret(byte[] signingKey) {
        this.signingKey = signingKey.clone();
        this.credentialKey = hmac(signingKey, "lrt-credential-version-v1");
    }

    public static JwtSecret load(String configuredSecret, Path secretFile) throws IOException {
        if (configuredSecret != null && !configuredSecret.isBlank()) {
            return new JwtSecret(decode(configuredSecret.trim()));
        }

        Path file = secretFile.toAbsolutePath().normalize();
        if (!Files.exists(file)) {
            createSecretFile(file);
        }
        return new JwtSecret(decode(Files.readString(file, StandardCharsets.UTF_8).trim()));
    }

    private static void createSecretFile(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        byte[] secret = new byte[32];
        new SecureRandom().nextBytes(secret);

        // Publish a complete key file without replacing an existing key.
        Path temporary = Files.createTempFile(file.getParent(), ".jwt-", ".tmp");
        try {
            Files.writeString(temporary, Base64.getEncoder().encodeToString(secret), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file);
            } catch (FileAlreadyExistsException ignored) {
                // Another instance has already created the key.
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static byte[] decode(String value) {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("JWT secret must be valid Base64", e);
        }
        if (key.length < 32) {
            throw new IllegalArgumentException("JWT secret must contain at least 32 bytes");
        }
        return key;
    }

    public byte[] signingKey() {
        return signingKey.clone();
    }

    public String credentialVersion(String audience, String passwordHash) {
        if (audience == null || passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("Account credential is missing");
        }
        byte[] version = hmac(credentialKey, audience + "\0" + passwordHash);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(version);
    }

    public boolean matchesCredential(String audience, String passwordHash, String version) {
        if (version == null || version.isBlank()) {
            return false;
        }
        String expected = credentialVersion(audience, passwordHash);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                version.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] hmac(byte[] key, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot calculate credential version", e);
        }
    }
}
