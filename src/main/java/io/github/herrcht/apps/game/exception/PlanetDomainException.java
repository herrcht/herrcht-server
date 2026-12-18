package io.github.herrcht.apps.game.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class PlanetDomainException extends DomainException {

    public PlanetDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public PlanetDomainException(ErrorCode errorCode, String customDetail) {
        super(errorCode, customDetail);
    }
}