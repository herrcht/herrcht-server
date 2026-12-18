package io.github.herrcht.apps.iam.repository;

import io.github.herrcht.apps.iam.domain.UserNicknameHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserNicknameHistoryRepository extends JpaRepository<UserNicknameHistory, UUID> {

    boolean existsByOldNicknameIgnoreCaseAndQuarantineUntilAfter(String oldNickname, OffsetDateTime now);

    Optional<UserNicknameHistory> findFirstByUserIdAndAdministrativeFalseOrderByChangedAtDesc(UUID userId);

    List<UserNicknameHistory> findAllByUserIdOrderByChangedAtDesc(UUID userId);
}