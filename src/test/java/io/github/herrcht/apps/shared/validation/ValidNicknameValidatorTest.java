package io.github.herrcht.apps.shared.validation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidNicknameValidatorTest {

    private final ValidNicknameValidator validator = new ValidNicknameValidator();

    @Test
    @DisplayName("Should delegate null check to @NotBlank")
    void shouldAcceptNull() {
        assertTrue(validator.isValid(null, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Arquiteto",
            "Imperador_01",
            "Nova-Era",
            "Commander Shepard",
            "Éowyn",
            "abc",
            "A1234567890123456789012345678901234567890123456789" // 50 chars
    })
    @DisplayName("Should accept valid nicknames")
    void shouldAcceptValidNicknames(String valid) {
        assertTrue(validator.isValid(valid, null), "Expected valid nickname: " + valid);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "ab",
            "A12345678901234567890123456789012345678901234567890", // 51 chars
            "_invalidStart",
            "invalidEnd-",
            "double  space",
            "user@domain",
            "<script>"
    })
    @DisplayName("Should reject invalid nicknames")
    void shouldRejectInvalidNicknames(String invalid) {
        assertFalse(validator.isValid(invalid, null), "Expected invalid nickname: " + invalid);
    }
}