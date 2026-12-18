package io.github.herrcht.apps.shared.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidLanguageCodeValidatorTest {

    private static Validator validator;

    private record LanguageHolder(@ValidLanguageCode String language) {
    }

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void acceptsNullAndBlankAsUnsetPreference() {
        assertTrue(validator.validate(new LanguageHolder(null)).isEmpty());
        assertTrue(validator.validate(new LanguageHolder("")).isEmpty());
        assertTrue(validator.validate(new LanguageHolder("   ")).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "pt", "pt-BR", "pt-br", "es-419", "fr-CA", "zh-Hans", "de"})
    void acceptsValidBcp47Tags(String tag) {
        Set<ConstraintViolation<LanguageHolder>> violations = validator.validate(new LanguageHolder(tag));
        assertTrue(violations.isEmpty(), () -> "Expected valid language tag: " + tag);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "pt_BR",
            "123",
            "e",
            "en-",
            "-BR",
            "en--US",
            "english-united-states",
            "<script>",
            "pt BR"
    })
    void rejectsInvalidLanguageTags(String invalidTag) {
        Set<ConstraintViolation<LanguageHolder>> violations = validator.validate(new LanguageHolder(invalidTag));
        assertFalse(violations.isEmpty(), () -> "Expected invalid language tag to fail: " + invalidTag);
    }
}