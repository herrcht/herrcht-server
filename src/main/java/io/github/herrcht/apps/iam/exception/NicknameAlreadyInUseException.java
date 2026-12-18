package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class NicknameAlreadyInUseException extends DomainException {
    public NicknameAlreadyInUseException() {
        super(ErrorCode.NICKNAME_ALREADY_IN_USE);
    }
}