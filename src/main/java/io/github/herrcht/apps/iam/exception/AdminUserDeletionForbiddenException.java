package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class AdminUserDeletionForbiddenException extends DomainException {
    public AdminUserDeletionForbiddenException() {
        super(ErrorCode.ADMIN_USER_DELETION_FORBIDDEN);
    }
}