package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class SecurityTokenExhaustedException extends DomainException {
    public SecurityTokenExhaustedException() {
        super(ErrorCode.SECURITY_TOKEN_EXHAUSTED);
    }
}