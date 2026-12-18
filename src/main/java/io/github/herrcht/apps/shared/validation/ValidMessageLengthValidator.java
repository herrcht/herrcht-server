package io.github.herrcht.apps.shared.validation;

import io.github.herrcht.apps.shared.config.ServerProperties;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ValidMessageLengthValidator implements ConstraintValidator<ValidMessageLength, String> {

    private final ServerProperties serverProperties;
    private ValidMessageLength.FieldType fieldType;

    @Override
    public void initialize(ValidMessageLength constraintAnnotation) {
        this.fieldType = constraintAnnotation.type();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true; // @NotBlank cuida da obrigatoriedade
        }
        int trimmedLength = value.trim().length();
        int maxAllowed = switch (fieldType) {
            case SUBJECT -> serverProperties.getMessaging().getMaxSubjectLength();
            case BODY -> serverProperties.getMessaging().getMaxBodyLength();
            case CHAT_MESSAGE -> serverProperties.getMessaging().getChat().getMaxMessageLength();
        };

        if (trimmedLength > maxAllowed) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                    "Must not exceed " + maxAllowed + " characters."
            ).addConstraintViolation();
            return false;
        }
        return true;
    }
}