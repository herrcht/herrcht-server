package io.github.herrcht.apps.moderation.web.dto;

import io.github.herrcht.apps.moderation.domain.ReportStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ReviewReportRequest(
        @NotNull(message = "Next report status is required.")
        ReportStatus status,

        @Size(max = 1000, message = "Resolution note must not exceed 1000 characters.")
        String resolutionNote,

        UUID resultingSanctionId
) {}