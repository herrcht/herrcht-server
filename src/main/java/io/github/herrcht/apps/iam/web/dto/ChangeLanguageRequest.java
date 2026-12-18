package io.github.herrcht.apps.iam.web.dto;

import io.github.herrcht.apps.shared.validation.ValidLanguageCode;

public record ChangeLanguageRequest(
        @ValidLanguageCode String preferredLanguage
) {
}