package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class RoleInUseException extends DomainException {
    public RoleInUseException() {
        super(ErrorCode.ROLE_IN_USE);
    }
}