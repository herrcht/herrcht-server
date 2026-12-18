package io.github.herrcht.apps.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = ValidRoleCodeValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidRoleCode {

    String message() default "Role code must be 3 to 50 characters long, start with a letter, and contain only letters, numbers, or underscores.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}