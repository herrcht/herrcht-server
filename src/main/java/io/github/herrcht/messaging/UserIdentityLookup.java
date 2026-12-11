package io.github.herrcht.messaging;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface UserIdentityLookup {

    record UserSummary(UUID id, String nickname) {}

    Optional<UserSummary> findById(UUID userId);

    Optional<UserSummary> findByEmail(String email);

    Optional<UserSummary> findByNickname(String nickname);

    Map<UUID, UserSummary> findAllByIds(Collection<UUID> userIds);
}