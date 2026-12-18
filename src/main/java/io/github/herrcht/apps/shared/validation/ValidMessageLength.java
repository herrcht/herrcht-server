package io.github.herrcht.apps.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = ValidMessageLengthValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidMessageLength {

    enum FieldType {
        SUBJECT,
        BODY,
        CHAT_MESSAGE
    }

    FieldType type();

    String message() default "Text exceeds the maximum allowed length for this server.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}