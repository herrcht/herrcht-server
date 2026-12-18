package io.github.herrcht.apps.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ValidPasswordValidator implements ConstraintValidator<ValidPassword, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        int len = value.length();
        if (len < NamingRules.PASSWORD_MIN_LENGTH || len > NamingRules.PASSWORD_MAX_LENGTH) {
            return false;
        }
        for (int i = 0; i < len; i++) {
            if (Character.isISOControl(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}