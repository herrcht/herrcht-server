package io.github.herrcht.planet.web.dto;

import io.github.herrcht.shared.validation.ValidColonyName;
import jakarta.validation.constraints.NotBlank;

public record ChangePlanet(
        @NotBlank(message = "Colony name is required")
        @ValidColonyName
        String name
) {
}