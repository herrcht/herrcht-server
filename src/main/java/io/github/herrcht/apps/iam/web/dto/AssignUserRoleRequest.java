package io.github.herrcht.apps.iam.web.dto;

import java.util.UUID;

public record AssignUserRoleRequest(
        UUID roleId
) {
}