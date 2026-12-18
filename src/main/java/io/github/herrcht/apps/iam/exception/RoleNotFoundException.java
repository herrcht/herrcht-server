package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class RoleNotFoundException extends DomainException {
    public RoleNotFoundException() {
        super(ErrorCode.ROLE_NOT_FOUND);
    }
}