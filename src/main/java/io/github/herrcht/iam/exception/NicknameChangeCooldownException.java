package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class NicknameChangeCooldownException extends DomainException {

    public NicknameChangeCooldownException() {
        super(ErrorCode.NICKNAME_CHANGE_COOLDOWN);
    }

    public NicknameChangeCooldownException(String detail) {
        super(ErrorCode.NICKNAME_CHANGE_COOLDOWN, detail);
    }
}