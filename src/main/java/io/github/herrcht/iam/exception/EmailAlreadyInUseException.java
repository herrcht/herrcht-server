package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class EmailAlreadyInUseException extends DomainException {
    public EmailAlreadyInUseException() {
        super(ErrorCode.EMAIL_ALREADY_IN_USE);
    }
}