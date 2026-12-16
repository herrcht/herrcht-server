package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class InvalidSecurityTokenException extends DomainException {
    public InvalidSecurityTokenException() {
        super(ErrorCode.INVALID_SECURITY_TOKEN);
    }

    public InvalidSecurityTokenException(String detail) {
        super(ErrorCode.INVALID_SECURITY_TOKEN, detail);
    }
}