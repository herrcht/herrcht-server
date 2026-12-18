package io.github.herrcht.apps.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.stereotype.Component;

@Component
public class ValidSanctionDurationValidator implements ConstraintValidator<ValidSanctionDuration, SanctionDurationHolder> {

    private static final int MAX_TEMP_MINUTES = 525_600; // 365 dias

    @Override
    public boolean isValid(SanctionDurationHolder value, ConstraintValidatorContext context) {
        if (value == null || value.sanctionTypeName() == null) {
            return true; // @NotNull no campo type cuida da obrigatoriedade
        }

        String type = value.sanctionTypeName();
        Integer duration = value.durationMinutes();

        if ("CHAT_MUTE".equals(type) || "TEMPORARY_BAN".equals(type)) {
            if (duration == null || duration <= 0 || duration > MAX_TEMP_MINUTES) {
                context.disableDefaultConstraintViolation();
                context.buildConstraintViolationWithTemplate(
                        "Duration in minutes must be between 1 and " + MAX_TEMP_MINUTES + " for " + type + "."
                ).addPropertyNode("durationMinutes").addConstraintViolation();
                return false;
            }
            return true;
        }

        if ("WARNING".equals(type) || "PERMANENT_BAN".equals(type)) {
            if (duration != null) {
                context.disableDefaultConstraintViolation();
                context.buildConstraintViolationWithTemplate(
                        "Duration must not be provided for " + type + "."
                ).addPropertyNode("durationMinutes").addConstraintViolation();
                return false;
            }
        }

        return true;
    }
}