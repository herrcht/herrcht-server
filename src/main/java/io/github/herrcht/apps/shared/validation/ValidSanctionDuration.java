package io.github.herrcht.apps.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = ValidSanctionDurationValidator.class)
@Target({ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidSanctionDuration {

    String message() default "Invalid sanction duration for the selected sanction type.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}