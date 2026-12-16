package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class ResendCooldownActiveException extends DomainException {
    public ResendCooldownActiveException(String detail) {
        super(ErrorCode.RESEND_COOLDOWN_ACTIVE, detail);
    }
}