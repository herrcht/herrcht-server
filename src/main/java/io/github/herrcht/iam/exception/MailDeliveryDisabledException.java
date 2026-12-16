package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class MailDeliveryDisabledException extends DomainException {
    public MailDeliveryDisabledException() {
        super(ErrorCode.MAIL_DELIVERY_DISABLED);
    }
}