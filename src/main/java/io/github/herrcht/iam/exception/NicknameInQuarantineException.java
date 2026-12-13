package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class NicknameInQuarantineException extends DomainException {

    public NicknameInQuarantineException() {
        super(ErrorCode.NICKNAME_IN_QUARANTINE);
    }

    public NicknameInQuarantineException(String detail) {
        super(ErrorCode.NICKNAME_IN_QUARANTINE, detail);
    }
}