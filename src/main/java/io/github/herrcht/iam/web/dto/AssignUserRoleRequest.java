package io.github.herrcht.iam.web.dto;

import java.util.UUID;

public record AssignUserRoleRequest(
        UUID roleId
) {
}