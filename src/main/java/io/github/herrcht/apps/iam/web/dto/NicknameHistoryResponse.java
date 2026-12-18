package io.github.herrcht.apps.iam.web.dto;

import io.github.herrcht.apps.iam.domain.UserNicknameHistory;

import java.time.OffsetDateTime;
import java.util.UUID;

public record NicknameHistoryResponse(
        UUID id,
        UUID userId,
        String oldNickname,
        String newNickname,
        boolean administrative,
        OffsetDateTime changedAt,
        OffsetDateTime quarantineUntil
) {
    public static NicknameHistoryResponse from(UserNicknameHistory entity) {
        return new NicknameHistoryResponse(
                entity.getId(),
                entity.getUserId(),
                entity.getOldNickname(),
                entity.getNewNickname(),
                entity.isAdministrative(),
                entity.getChangedAt(),
                entity.getQuarantineUntil()
        );
    }
}