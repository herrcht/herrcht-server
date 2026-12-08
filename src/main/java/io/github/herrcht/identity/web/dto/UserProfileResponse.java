package io.github.herrcht.identity.web.dto;

import io.github.herrcht.identity.domain.UserEntity;

import java.time.OffsetDateTime;
import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        String nickname,
        String email,
        OffsetDateTime createdAt
) {
    public static UserProfileResponse from(UserEntity user) {
        return new UserProfileResponse(
                user.getId(),
                user.getNickname(),
                user.getEmail(),
                user.getCreatedAt()
        );
    }
}