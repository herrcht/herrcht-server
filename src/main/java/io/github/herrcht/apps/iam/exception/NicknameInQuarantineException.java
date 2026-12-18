package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class NicknameInQuarantineException extends DomainException {

    public NicknameInQuarantineException() {
        super(ErrorCode.NICKNAME_IN_QUARANTINE);
    }

    public NicknameInQuarantineException(String detail) {
        super(ErrorCode.NICKNAME_IN_QUARANTINE, detail);
    }
}