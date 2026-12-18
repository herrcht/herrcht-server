package io.github.herrcht.apps.shared.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public abstract class DomainException extends RuntimeException {

    private final ErrorCode errorCode;
    private final HttpStatus status;

    protected DomainException(ErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultDetail());
    }

    protected DomainException(ErrorCode errorCode, String detail) {
        super(detail);
        this.errorCode = errorCode;
        this.status = errorCode.getDefaultStatus();
    }
}