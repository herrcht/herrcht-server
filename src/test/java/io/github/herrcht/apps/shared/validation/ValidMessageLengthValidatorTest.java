package io.github.herrcht.apps.shared.validation;

import io.github.herrcht.apps.shared.config.ServerProperties;
import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ValidMessageLengthValidatorTest {

    @Mock
    private ConstraintValidatorContext context;

    @Mock
    private ConstraintValidatorContext.ConstraintViolationBuilder violationBuilder;

    private ServerProperties serverProperties;
    private ValidMessageLengthValidator validator;

    @BeforeEach
    void setUp() {
        serverProperties = new ServerProperties();
        serverProperties.getMessaging().setMaxSubjectLength(50);
        serverProperties.getMessaging().setMaxBodyLength(200);
        serverProperties.getMessaging().getChat().setMaxMessageLength(100);
        validator = new ValidMessageLengthValidator(serverProperties);
    }

    private void initType(ValidMessageLength.FieldType type) {
        ValidMessageLength annotation = mock(ValidMessageLength.class);
        when(annotation.type()).thenReturn(type);
        validator.initialize(annotation);
    }

    @Test
    @DisplayName("Should validate SUBJECT, BODY, and CHAT_MESSAGE against configured ServerProperties limits")
    void shouldValidateConfiguredLimits() {
        initType(ValidMessageLength.FieldType.SUBJECT);
        assertTrue(validator.isValid("  Valid Subject  ", context));

        when(context.buildConstraintViolationWithTemplate(anyString())).thenReturn(violationBuilder);
        assertFalse(validator.isValid("x".repeat(51), context));

        initType(ValidMessageLength.FieldType.BODY);
        assertTrue(validator.isValid("x".repeat(200), context));
        assertFalse(validator.isValid("x".repeat(201), context));

        initType(ValidMessageLength.FieldType.CHAT_MESSAGE);
        assertTrue(validator.isValid("x".repeat(100), context));
        assertFalse(validator.isValid("x".repeat(101), context));
    }

    @Test
    @DisplayName("Should return true for null or blank strings so @NotBlank handles presence")
    void shouldIgnoreNullOrBlank() {
        initType(ValidMessageLength.FieldType.SUBJECT);
        assertTrue(validator.isValid(null, context));
        assertTrue(validator.isValid("   ", context));
    }
}