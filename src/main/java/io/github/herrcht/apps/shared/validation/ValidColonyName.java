package io.github.herrcht.apps.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = ValidColonyNameValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidColonyName {

    String message() default "Colony name must be 3 to 40 characters long and contain only letters, numbers, single spaces, hyphens, or apostrophes.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}