package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class RoleCodeAlreadyInUseException extends DomainException {
    public RoleCodeAlreadyInUseException() {
        super(ErrorCode.ROLE_CODE_ALREADY_IN_USE);
    }
}