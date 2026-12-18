package io.github.herrcht.apps.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Locale;
import java.util.regex.Pattern;

public class ValidLanguageCodeValidator implements ConstraintValidator<ValidLanguageCode, String> {

    private static final Pattern BCP47_PATTERN = Pattern.compile("^[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8})*$");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }
        String trimmed = value.trim();
        if (trimmed.length() > 16 || !BCP47_PATTERN.matcher(trimmed).matches()) {
            return false;
        }
        Locale locale = Locale.forLanguageTag(trimmed);
        return !"und".equals(locale.toLanguageTag());
    }
}