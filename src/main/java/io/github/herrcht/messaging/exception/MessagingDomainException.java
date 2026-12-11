package io.github.herrcht.messaging.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class MessagingDomainException extends DomainException {

    public MessagingDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public MessagingDomainException(ErrorCode errorCode, String detail) {
        super(errorCode, detail);
    }
}