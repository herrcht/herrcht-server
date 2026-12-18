package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class VerifiedEmailRequiredException extends DomainException {
    public VerifiedEmailRequiredException() {
        super(ErrorCode.VERIFIED_EMAIL_REQUIRED);
    }
}