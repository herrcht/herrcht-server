package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class ResendCooldownActiveException extends DomainException {
    public ResendCooldownActiveException(String detail) {
        super(ErrorCode.RESEND_COOLDOWN_ACTIVE, detail);
    }
}