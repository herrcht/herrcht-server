package io.github.herrcht.apps.shared.validation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidRoleCodeValidatorTest {

    private final ValidRoleCodeValidator validator = new ValidRoleCodeValidator();

    @Test
    void shouldAcceptValidRoleCodes() {
        assertTrue(validator.isValid(null, null)); // delega obrigatoriedade para @NotBlank
        assertTrue(validator.isValid("MODERATOR", null));
        assertTrue(validator.isValid("SUPPORT_LEAD", null));
        assertTrue(validator.isValid("Tier2_Mod", null));
        assertTrue(validator.isValid("  event_manager ", null));
    }

    @Test
    void shouldRejectInvalidRoleCodes() {
        assertFalse(validator.isValid("", null));
        assertFalse(validator.isValid("AB", null)); // < 3
        assertFalse(validator.isValid("A".repeat(51), null)); // > 50
        assertFalse(validator.isValid("1_ADMIN", null)); // começa com número
        assertFalse(validator.isValid("_ADMIN", null)); // começa com underscore
        assertFalse(validator.isValid("SUPER ADMIN", null)); // contém espaço
        assertFalse(validator.isValid("SUPER-ADMIN", null)); // contém hífen
    }
}