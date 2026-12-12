package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class AccountBannedException extends DomainException {

    public AccountBannedException() {
        super(ErrorCode.ACCOUNT_BANNED);
    }

    public AccountBannedException(String detail) {
        super(ErrorCode.ACCOUNT_BANNED, detail);
    }
}