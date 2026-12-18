package io.github.herrcht.apps.shared.validation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidPasswordValidatorTest {

    private final ValidPasswordValidator validator = new ValidPasswordValidator();

    @Test
    void shouldAcceptValidPasswords() {
        assertTrue(validator.isValid(null, null)); // delega obrigatoriedade para @NotBlank
        assertTrue(validator.isValid("Secret1234567!", null));
        assertTrue(validator.isValid("Pass With Spaces 123", null));
        assertTrue(validator.isValid("A".repeat(12), null));
        assertTrue(validator.isValid("A".repeat(128), null));
    }

    @Test
    void shouldRejectInvalidPasswords() {
        assertFalse(validator.isValid("", null));
        assertFalse(validator.isValid("1234567", null)); // < 8
        assertFalse(validator.isValid("A".repeat(129), null)); // > 128
        assertFalse(validator.isValid("Secret\n123!", null)); // caractere de controle
        assertFalse(validator.isValid("Secret\t123!", null)); // tabulação
    }
}