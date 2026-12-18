package io.github.herrcht.apps.shared.validation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidColonyNameValidatorTest {

    private final ValidColonyNameValidator validator = new ValidColonyNameValidator();

    @Test
    @DisplayName("Should delegate null check to @NotBlank")
    void shouldAcceptNull() {
        assertTrue(validator.isValid(null, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Nova Prime",
            "Vanguard IV",
            "Aethel's Reach",
            "New-Terra 7",
            "São Jorge",
            "Sol",
            "A123456789012345678901234567890123456789" // 40 chars
    })
    @DisplayName("Should accept valid colony names")
    void shouldAcceptValidColonyNames(String valid) {
        assertTrue(validator.isValid(valid, null), "Expected valid colony name: " + valid);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "No",
            "A1234567890123456789012345678901234567890", // 41 chars
            "-LeadingHyphen",
            "TrailingSpace'",
            "Double  Space",
            "Colony_Under",
            "Base#1"
    })
    @DisplayName("Should reject invalid colony names")
    void shouldRejectInvalidColonyNames(String invalid) {
        assertFalse(validator.isValid(invalid, null), "Expected invalid colony name: " + invalid);
    }
}