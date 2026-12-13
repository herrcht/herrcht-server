package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class UserNotFoundException extends DomainException {
    public UserNotFoundException() {
        super(ErrorCode.USER_NOT_FOUND);
    }
}