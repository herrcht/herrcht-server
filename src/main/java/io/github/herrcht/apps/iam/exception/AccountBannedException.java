package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class AccountBannedException extends DomainException {

    public AccountBannedException() {
        super(ErrorCode.ACCOUNT_BANNED);
    }

    public AccountBannedException(String detail) {
        super(ErrorCode.ACCOUNT_BANNED, detail);
    }
}