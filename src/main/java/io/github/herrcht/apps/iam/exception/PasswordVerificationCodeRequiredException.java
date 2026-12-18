package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class PasswordVerificationCodeRequiredException extends DomainException {
    public PasswordVerificationCodeRequiredException() {
        super(ErrorCode.PASSWORD_VERIFICATION_CODE_REQUIRED);
    }
}