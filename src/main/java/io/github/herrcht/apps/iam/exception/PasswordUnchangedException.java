package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class PasswordUnchangedException extends DomainException {
    public PasswordUnchangedException() {
        super(ErrorCode.PASSWORD_UNCHANGED);
    }
}