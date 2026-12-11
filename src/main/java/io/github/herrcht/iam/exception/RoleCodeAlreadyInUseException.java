package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class RoleCodeAlreadyInUseException extends DomainException {
    public RoleCodeAlreadyInUseException() {
        super(ErrorCode.ROLE_CODE_ALREADY_IN_USE);
    }
}