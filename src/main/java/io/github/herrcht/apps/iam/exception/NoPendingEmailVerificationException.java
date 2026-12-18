package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class NoPendingEmailVerificationException extends DomainException {
    public NoPendingEmailVerificationException() {
        super(ErrorCode.NO_PENDING_EMAIL_VERIFICATION);
    }
}