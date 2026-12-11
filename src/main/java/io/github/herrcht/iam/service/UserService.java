package io.github.herrcht.iam.service;

import io.github.herrcht.iam.AuthenticatedUser;
import io.github.herrcht.iam.Permission;
import io.github.herrcht.iam.domain.Role;
import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.exception.*;
import io.github.herrcht.iam.repository.RoleRepository;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.iam.web.dto.ChangeNickname;
import io.github.herrcht.iam.web.dto.UserProfileResponse;
import io.github.herrcht.shared.config.ServerProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final ServerProperties serverProperties;
    private final SessionService sessionService;

    // --- Autoatendimento do próprio jogador ---

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        User user = findUserOrThrow(userId);
        return UserProfileResponse.from(user);
    }

    @Transactional
    public UserProfileResponse changeNickname(UUID userId, ChangeNickname request) {
        User user = findUserOrThrow(userId);
        return applyNicknameChange(user, request.nickname());
    }

    // --- Operações Administrativas ---

    @Transactional(readOnly = true)
    public Page<UserProfileResponse> listUsers(String query, Pageable pageable) {
        if (query != null && !query.isBlank()) {
            String trimmed = query.trim();
            return userRepository
                    .findByNicknameContainingIgnoreCaseOrEmailContainingIgnoreCase(trimmed, trimmed, pageable)
                    .map(UserProfileResponse::from);
        }
        return userRepository.findAll(pageable).map(UserProfileResponse::from);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getUser(UUID userId) {
        return UserProfileResponse.from(findUserOrThrow(userId));
    }

    @Transactional
    public UserProfileResponse createUser(String nickname, String email, String rawPassword, UUID roleId) {
        String normalizedNickname = nickname.trim();
        String normalizedEmail = email.trim().toLowerCase();

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyInUseException();
        }
        if (userRepository.existsByNickname(normalizedNickname)) {
            throw new NicknameAlreadyInUseException();
        }

        Role resolvedRole = resolveRoleForAssignment(roleId);

        User user = User.builder()
                .nickname(normalizedNickname)
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(resolvedRole)
                .build();

        return UserProfileResponse.from(userRepository.save(user));
    }

    @Transactional
    public UserProfileResponse assignRole(UUID targetUserId, UUID roleId) {
        User user = findUserOrThrow(targetUserId);
        Role resolvedRole = resolveRoleForAssignment(roleId);

        user.setRole(resolvedRole);
        User saved = userRepository.save(user);

        // Revoga sessões ativas para que novas permissões/restrições entrem em vigor imediatamente
        sessionService.revokeAllByPrincipalEmail(saved.getEmail());

        return UserProfileResponse.from(saved);
    }

    @Transactional
    public UserProfileResponse adminChangeNickname(UUID targetUserId, String newNickname) {
        if (!serverProperties.getAdmin().isUserRenameEnabled()) {
            throw new AdminFeatureDisabledException();
        }
        User user = findUserOrThrow(targetUserId);
        return applyNicknameChange(user, newNickname);
    }

    @Transactional
    public void adminResetPassword(UUID targetUserId, String newRawPassword) {
        if (!serverProperties.getAdmin().isUserPasswordResetEnabled()) {
            throw new AdminFeatureDisabledException();
        }
        User user = findUserOrThrow(targetUserId);
        user.setPasswordHash(passwordEncoder.encode(newRawPassword));
        userRepository.save(user);

        // Derruba sessões ativas comprometidas/antigas após reset de senha
        sessionService.revokeAllByPrincipalEmail(user.getEmail());
    }

    @Transactional
    public void deleteUser(UUID targetUserId) {
        if (!serverProperties.getAdmin().isUserDeleteEnabled()) {
            throw new AdminFeatureDisabledException();
        }
        User user = findUserOrThrow(targetUserId);
        if (isAdminUser(user)) {
            throw new AdminUserDeletionForbiddenException();
        }

        String email = user.getEmail();
        userRepository.delete(user);
        sessionService.revokeAllByPrincipalEmail(email);
    }

    private boolean isAdminUser(User user) {
        Role role = user.getRole();
        if (role == null) {
            return false;
        }
        if ("ADMIN".equals(role.getCode())) {
            return true;
        }
        return role.getPermissions() != null && role.getPermissions().contains(Permission.ROLE_ADMIN);
    }

    private User findUserOrThrow(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(UserNotFoundException::new);
    }

    private Role resolveRoleForAssignment(UUID roleId) {
        if (roleId == null) {
            return null; // Fallback automático para PLAYER
        }
        Role role = roleRepository.findById(roleId)
                .orElseThrow(RoleNotFoundException::new);
        // Se atribuir explicitamente a role nativa PLAYER, normaliza para null (fallback padrão)
        if (AuthenticatedUser.DEFAULT_ROLE_CODE.equals(role.getCode())) {
            return null;
        }
        return role;
    }

    private UserProfileResponse applyNicknameChange(User user, String rawNickname) {
        String normalizedNickname = rawNickname.trim();
        if (!user.getNickname().equals(normalizedNickname)
                && userRepository.existsByNickname(normalizedNickname)) {
            throw new NicknameAlreadyInUseException();
        }
        user.setNickname(normalizedNickname);
        return UserProfileResponse.from(userRepository.save(user));
    }
}