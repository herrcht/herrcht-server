package io.github.herrcht.apps.iam.exception;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;

public class AdminFeatureDisabledException extends DomainException {
    public AdminFeatureDisabledException() {
        super(ErrorCode.FEATURE_DISABLED);
    }
}