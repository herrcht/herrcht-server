package io.github.herrcht.apps.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = ValidNicknameValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidNickname {

    String message() default "Nickname must be 3 to 50 characters long and contain only letters, numbers, single spaces, underscores, or hyphens.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}