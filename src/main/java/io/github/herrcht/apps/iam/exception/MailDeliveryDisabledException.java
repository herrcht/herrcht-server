package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class MailDeliveryDisabledException extends DomainException {
    public MailDeliveryDisabledException() {
        super(ErrorCode.MAIL_DELIVERY_DISABLED);
    }
}