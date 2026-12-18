package io.github.herrcht.apps.moderation.web.dto;

import io.github.herrcht.apps.moderation.domain.ReportCategory;
import io.github.herrcht.apps.moderation.domain.ReportSourceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record SubmitReportRequest(
        @NotBlank(message = "Target player nickname is required.")
        @Size(max = 50, message = "Target player nickname must not exceed 50 characters.")
        String targetNickname,

        @NotNull(message = "Report category is required.")
        ReportCategory category,

        ReportSourceType sourceType,

        UUID referenceId,

        @NotBlank(message = "Report description is required.")
        @Size(min = 10, max = 2000, message = "Report description must be between 10 and 2000 characters.")
        String description
) {}