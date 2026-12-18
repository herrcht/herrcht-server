package io.github.herrcht.apps.iam.web.dto;

import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.domain.Role;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record RoleResponse(
        UUID id,
        String code,
        String name,
        String description,
        boolean system,
        int priority,
        List<String> permissions,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static RoleResponse from(Role role) {
        List<String> sortedPermissions = role.getPermissions() == null
                ? List.of()
                : role.getPermissions().stream()
                .map(Permission::name)
                .sorted(Comparator.naturalOrder())
                .toList();

        return new RoleResponse(
                role.getId(),
                role.getCode(),
                role.getName(),
                role.getDescription(),
                role.isSystem(),
                role.getPriority(),
                sortedPermissions,
                role.getCreatedAt(),
                role.getUpdatedAt()
        );
    }
}