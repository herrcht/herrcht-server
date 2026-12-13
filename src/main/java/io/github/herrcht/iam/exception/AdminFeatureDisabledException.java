package io.github.herrcht.iam.exception;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;

public class AdminFeatureDisabledException extends DomainException {
    public AdminFeatureDisabledException() {
        super(ErrorCode.FEATURE_DISABLED);
    }
}