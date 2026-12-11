package io.github.herrcht.iam.service;

import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.messaging.UserIdentityLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class IamUserIdentityLookupAdapter implements UserIdentityLookup {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<UserSummary> findById(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return userRepository.findById(userId)
                .map(u -> new UserSummary(u.getId(), u.getNickname()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserSummary> findByNickname(String nickname) {
        if (nickname == null || nickname.isBlank()) {
            return Optional.empty();
        }
        return userRepository.findByNicknameIgnoreCase(nickname.trim())
                .map(u -> new UserSummary(u.getId(), u.getNickname()));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, UserSummary> findAllByIds(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(
                        User::getId,
                        u -> new UserSummary(u.getId(), u.getNickname())
                ));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserSummary> findByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        return userRepository.findByEmail(email.trim())
                .map(u -> new UserSummary(u.getId(), u.getNickname()));
    }
}