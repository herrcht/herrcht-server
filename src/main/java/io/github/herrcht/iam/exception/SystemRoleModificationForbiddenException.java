package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class SystemRoleModificationForbiddenException extends DomainException {
    public SystemRoleModificationForbiddenException() {
        super(ErrorCode.SYSTEM_ROLE_MODIFICATION_FORBIDDEN);
    }
}