package io.github.herrcht.apps.moderation.web.dto;

import io.github.herrcht.apps.moderation.domain.SanctionType;
import io.github.herrcht.apps.shared.validation.SanctionDurationHolder;
import io.github.herrcht.apps.shared.validation.ValidSanctionDuration;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@ValidSanctionDuration
public record IssueSanctionRequest(
        @NotBlank(message = "Target player nickname is required.")
        @Size(max = 50, message = "Target player nickname must not exceed 50 characters.")
        String targetNickname,

        @NotNull(message = "Sanction type is required.")
        SanctionType type,

        Integer durationMinutes,

        @NotBlank(message = "Sanction reason is required.")
        @Size(min = 5, max = 1000, message = "Sanction reason must be between 5 and 1000 characters.")
        String reason,

        @Size(max = 1000, message = "Internal note must not exceed 1000 characters.")
        String internalNote,

        UUID reportId
) implements SanctionDurationHolder {

    @Override
    public String sanctionTypeName() {
        return type != null ? type.name() : null;
    }
}