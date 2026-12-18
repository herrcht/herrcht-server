package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class EmailAlreadyInUseException extends DomainException {
    public EmailAlreadyInUseException() {
        super(ErrorCode.EMAIL_ALREADY_IN_USE);
    }
}