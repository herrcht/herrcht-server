package io.github.herrcht.identity.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class RegistrationDisabledException extends DomainException {
    public RegistrationDisabledException() {
        super(ErrorCode.REGISTRATION_DISABLED);
    }
}