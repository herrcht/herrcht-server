package io.github.herrcht.apps.messaging.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class MessagingDomainException extends DomainException {

    public MessagingDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public MessagingDomainException(ErrorCode errorCode, String detail) {
        super(errorCode, detail);
    }
}