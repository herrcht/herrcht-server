package io.github.herrcht.apps.iam.service;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Component
public class AccountSecurityTokenGenerator {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * Gera código numérico de 6 dígitos (000000–999999) usando CSPRNG.
     */
    public String generateNumericCode() {
        int value = SECURE_RANDOM.nextInt(1_000_000);
        return String.format("%06d", value);
    }

    /**
     * Gera token opaco URL-safe de 256 bits (43 caracteres Base64URL sem padding) para links de reversão.
     */
    public String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Calcula hash SHA-256 em hexadecimal minúsculo (64 chars) para persistência segura no banco.
     */
    public String sha256Hex(String rawSecret) {
        if (rawSecret == null) {
            throw new IllegalArgumentException("Secret must not be null");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawSecret.trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    /**
     * Comparação em tempo constante entre o código/token informado e o hash armazenado.
     */
    public boolean matches(String rawSecret, String expectedHashHex) {
        if (rawSecret == null || expectedHashHex == null) {
            return false;
        }
        byte[] actual = sha256Hex(rawSecret).getBytes(StandardCharsets.UTF_8);
        byte[] expected = expectedHashHex.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(actual, expected);
    }
}