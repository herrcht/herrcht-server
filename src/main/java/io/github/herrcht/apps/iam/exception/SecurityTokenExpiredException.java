package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class SecurityTokenExpiredException extends DomainException {
    public SecurityTokenExpiredException() {
        super(ErrorCode.SECURITY_TOKEN_EXPIRED);
    }
}