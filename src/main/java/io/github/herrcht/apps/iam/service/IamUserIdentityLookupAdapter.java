package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.shared.integration.UserIdentityLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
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

    @Override
    @Transactional(readOnly = true)
    public List<UUID> findAllNonStaffUserIds() {
        return userRepository.findAll().stream()
                .filter(user -> {
                    if (user.getRole() == null) {
                        return true;
                    }
                    var effective = Permission.resolveEffectivePermissions(
                            user.getRole().getCode(),
                            user.getRole().getPermissions()
                    );
                    return !effective.contains(Permission.ROLE_ADMIN)
                            && !effective.contains(Permission.ROLE_MODERATOR)
                            && !effective.contains(Permission.CHAT_STAFF_ACCESS);
                })
                .map(User::getId)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> findAllUserIdsByRoleCode(String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            return List.of();
        }
        String normalized = roleCode.trim().toUpperCase(java.util.Locale.ROOT);
        return userRepository.findAll().stream()
                .filter(user -> {
                    String effectiveRoleCode = user.getRole() != null
                            ? user.getRole().getCode().toUpperCase(java.util.Locale.ROOT)
                            : Permission.DEFAULT_ROLE_CODE;
                    return normalized.equals(effectiveRoleCode);
                })
                .map(User::getId)
                .toList();
    }
}