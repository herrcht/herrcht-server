package io.github.herrcht.apps.iam.web.dto;

import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.domain.User;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        String nickname,
        String email,
        boolean emailVerified,
        OffsetDateTime emailVerifiedAt,
        String preferredLanguage,
        String role,
        List<String> permissions,
        OffsetDateTime nextNicknameChangeAt,
        OffsetDateTime createdAt
) {
    public static UserProfileResponse from(User user) {
        return from(user, null);
    }

    public static UserProfileResponse from(User user, OffsetDateTime nextNicknameChangeAt) {
        Role userRole = user.getRole();
        String roleCode = (userRole != null && userRole.getCode() != null && !userRole.getCode().isBlank())
                ? userRole.getCode()
                : Permission.DEFAULT_ROLE_CODE;

        Set<Permission> effective = Permission.resolveEffectivePermissions(
                roleCode,
                userRole != null ? userRole.getPermissions() : Set.of()
        );

        List<String> permissionNames = effective.stream()
                .map(Permission::name)
                .sorted(Comparator.naturalOrder())
                .toList();

        return new UserProfileResponse(
                user.getId(),
                user.getNickname(),
                user.getEmail(),
                user.isEmailVerified(),
                user.getEmailVerifiedAt(),
                user.getPreferredLanguage(),
                roleCode,
                permissionNames,
                nextNicknameChangeAt,
                user.getCreatedAt()
        );
    }
}