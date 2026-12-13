package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class AdminUserDeletionForbiddenException extends DomainException {
    public AdminUserDeletionForbiddenException() {
        super(ErrorCode.ADMIN_USER_DELETION_FORBIDDEN);
    }
}