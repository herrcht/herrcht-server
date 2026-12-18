package io.github.herrcht.apps.iam.web.dto;

import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.shared.validation.ValidRoleCode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record CreateRoleRequest(
        @NotBlank(message = "Role code is required.")
        @ValidRoleCode
        String code,

        @NotBlank(message = "Role name is required.")
        @Size(min = 2, max = 100, message = "Role name must be between 2 and 100 characters.")
        String name,

        @Size(max = 255, message = "Role description must not exceed 255 characters.")
        String description,

        Integer priority,

        Set<Permission> permissions
) {
    public int resolvedPriority() {
        return priority != null ? priority : 10;
    }
}