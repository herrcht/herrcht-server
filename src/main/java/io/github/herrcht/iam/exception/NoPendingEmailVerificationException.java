package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class NoPendingEmailVerificationException extends DomainException {
    public NoPendingEmailVerificationException() {
        super(ErrorCode.NO_PENDING_EMAIL_VERIFICATION);
    }
}