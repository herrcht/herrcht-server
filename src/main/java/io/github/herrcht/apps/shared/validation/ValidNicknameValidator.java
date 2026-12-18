package io.github.herrcht.apps.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ValidNicknameValidator implements ConstraintValidator<ValidNickname, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        String trimmed = value.trim();
        if (trimmed.length() < NamingRules.NICKNAME_MIN_LENGTH
                || trimmed.length() > NamingRules.NICKNAME_MAX_LENGTH) {
            return false;
        }
        return NamingRules.NICKNAME_PATTERN.matcher(trimmed).matches();
    }
}