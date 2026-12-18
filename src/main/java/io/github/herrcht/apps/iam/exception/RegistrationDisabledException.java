package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class RegistrationDisabledException extends DomainException {
    public RegistrationDisabledException() {
        super(ErrorCode.REGISTRATION_DISABLED);
    }
}