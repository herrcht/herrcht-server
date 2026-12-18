package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class RoleInUseException extends DomainException {
    public RoleInUseException() {
        super(ErrorCode.ROLE_IN_USE);
    }
}