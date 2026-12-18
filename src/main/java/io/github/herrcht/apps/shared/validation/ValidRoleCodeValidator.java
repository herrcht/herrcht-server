package io.github.herrcht.apps.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ValidRoleCodeValidator implements ConstraintValidator<ValidRoleCode, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        String trimmed = value.trim();
        if (trimmed.length() < NamingRules.ROLE_CODE_MIN_LENGTH
                || trimmed.length() > NamingRules.ROLE_CODE_MAX_LENGTH) {
            return false;
        }
        return NamingRules.ROLE_CODE_PATTERN.matcher(trimmed).matches();
    }
}