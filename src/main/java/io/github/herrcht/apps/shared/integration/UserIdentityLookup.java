package io.github.herrcht.apps.shared.integration;

import java.util.*;

public interface UserIdentityLookup {

    record UserSummary(UUID id, String nickname) {}

    Optional<UserSummary> findById(UUID userId);

    Optional<UserSummary> findByEmail(String email);

    Optional<UserSummary> findByNickname(String nickname);

    Map<UUID, UserSummary> findAllByIds(Collection<UUID> userIds);

    List<UUID> findAllNonStaffUserIds();

    List<UUID> findAllUserIdsByRoleCode(String roleCode);
}