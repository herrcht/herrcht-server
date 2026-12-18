package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class SystemRoleModificationForbiddenException extends DomainException {
    public SystemRoleModificationForbiddenException() {
        super(ErrorCode.SYSTEM_ROLE_MODIFICATION_FORBIDDEN);
    }
}