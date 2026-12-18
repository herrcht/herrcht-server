package io.github.herrcht.apps.moderation.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class ModerationDomainException extends DomainException {

    public ModerationDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public ModerationDomainException(ErrorCode errorCode, String detail) {
        super(errorCode, detail);
    }
}