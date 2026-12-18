package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class NicknameChangeCooldownException extends DomainException {

    public NicknameChangeCooldownException() {
        super(ErrorCode.NICKNAME_CHANGE_COOLDOWN);
    }

    public NicknameChangeCooldownException(String detail) {
        super(ErrorCode.NICKNAME_CHANGE_COOLDOWN, detail);
    }
}