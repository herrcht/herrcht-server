package io.github.herrcht.iam.web.dto;

import io.github.herrcht.shared.validation.ValidLanguageCode;

public record ChangeLanguageRequest(
        @ValidLanguageCode String preferredLanguage
) {
}