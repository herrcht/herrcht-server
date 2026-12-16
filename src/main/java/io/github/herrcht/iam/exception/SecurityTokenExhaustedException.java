package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class SecurityTokenExhaustedException extends DomainException {
    public SecurityTokenExhaustedException() {
        super(ErrorCode.SECURITY_TOKEN_EXHAUSTED);
    }
}