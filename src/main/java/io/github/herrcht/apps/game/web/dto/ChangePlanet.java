package io.github.herrcht.apps.game.web.dto;

import io.github.herrcht.apps.shared.validation.ValidColonyName;
import jakarta.validation.constraints.NotBlank;

public record ChangePlanet(
        @NotBlank(message = "Colony name is required")
        @ValidColonyName
        String name
) {
}