package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class PasswordVerificationCodeRequiredException extends DomainException {
    public PasswordVerificationCodeRequiredException() {
        super(ErrorCode.PASSWORD_VERIFICATION_CODE_REQUIRED);
    }
}