package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class InvalidSecurityTokenException extends DomainException {
    public InvalidSecurityTokenException() {
        super(ErrorCode.INVALID_SECURITY_TOKEN);
    }

    public InvalidSecurityTokenException(String detail) {
        super(ErrorCode.INVALID_SECURITY_TOKEN, detail);
    }
}