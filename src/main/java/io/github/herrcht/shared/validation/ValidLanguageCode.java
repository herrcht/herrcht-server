package io.github.herrcht.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy = ValidLanguageCodeValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidLanguageCode {

    String message() default "Invalid language code. Expected a valid BCP-47 tag (e.g., en, pt-BR, es).";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}