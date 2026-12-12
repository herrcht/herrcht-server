package io.github.herrcht.moderation.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class ModerationDomainException extends DomainException {

    public ModerationDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public ModerationDomainException(ErrorCode errorCode, String detail) {
        super(errorCode, detail);
    }
}