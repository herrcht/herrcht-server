package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class SecurityTokenExpiredException extends DomainException {
    public SecurityTokenExpiredException() {
        super(ErrorCode.SECURITY_TOKEN_EXPIRED);
    }
}