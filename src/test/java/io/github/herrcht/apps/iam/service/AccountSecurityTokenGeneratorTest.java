package io.github.herrcht.apps.iam.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AccountSecurityTokenGeneratorTest {

    private final AccountSecurityTokenGenerator generator = new AccountSecurityTokenGenerator();

    @Test
    @DisplayName("Should generate 6-digit zero-padded numeric verification codes")
    void generatesValidSixDigitNumericCodes() {
        Set<String> generated = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String code = generator.generateNumericCode();
            assertNotNull(code);
            assertEquals(6, code.length());
            assertTrue(code.matches("^\\d{6}$"), () -> "Expected 6 digits, got: " + code);
            generated.add(code);
        }
        assertTrue(generated.size() > 150, "Expected high entropy across generated 6-digit codes");
    }

    @Test
    @DisplayName("Should generate unique 256-bit Base64URL opaque tokens without padding")
    void generatesUniqueUrlSafeOpaqueTokens() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            String token = generator.generateOpaqueToken();
            assertNotNull(token);
            assertEquals(43, token.length());
            assertTrue(token.matches("^[A-Za-z0-9_-]{43}$"), () -> "Expected Base64URL without padding, got: " + token);
            assertTrue(tokens.add(token), "Expected unique opaque token");
        }
    }

    @Test
    @DisplayName("Should produce deterministic SHA-256 hex hashes and match in constant time")
    void hashesAndMatchesSecretsDeterministically() {
        String rawCode = "482910";
        String hash1 = generator.sha256Hex(rawCode);
        String hash2 = generator.sha256Hex("  482910  ");

        assertEquals(64, hash1.length());
        assertTrue(hash1.matches("^[0-9a-f]{64}$"));
        assertEquals(hash1, hash2);

        assertTrue(generator.matches("482910", hash1));
        assertTrue(generator.matches(" 482910 ", hash1));
        assertFalse(generator.matches("482911", hash1));
        assertFalse(generator.matches(null, hash1));
        assertFalse(generator.matches("482910", null));
    }

    @Test
    @DisplayName("Should reject null input when hashing")
    void rejectsNullWhenHashing() {
        assertThrows(IllegalArgumentException.class, () -> generator.sha256Hex(null));
    }
}