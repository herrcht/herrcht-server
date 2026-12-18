package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class UserNotFoundException extends DomainException {
    public UserNotFoundException() {
        super(ErrorCode.USER_NOT_FOUND);
    }
}