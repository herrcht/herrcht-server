package io.github.herrcht.apps.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ValidColonyNameValidator implements ConstraintValidator<ValidColonyName, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        String trimmed = value.trim();
        if (trimmed.length() < NamingRules.COLONY_NAME_MIN_LENGTH
                || trimmed.length() > NamingRules.COLONY_NAME_MAX_LENGTH) {
            return false;
        }
        return NamingRules.COLONY_NAME_PATTERN.matcher(trimmed).matches();
    }
}