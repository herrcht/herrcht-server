package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class VerifiedEmailRequiredException extends DomainException {
    public VerifiedEmailRequiredException() {
        super(ErrorCode.VERIFIED_EMAIL_REQUIRED);
    }
}