package io.github.herrcht.identity.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class NicknameAlreadyInUseException extends DomainException {
    public NicknameAlreadyInUseException() {
        super(ErrorCode.NICKNAME_ALREADY_IN_USE);
    }
}