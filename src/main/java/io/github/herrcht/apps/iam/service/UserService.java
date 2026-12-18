package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.AuthenticatedUser;
import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.SecurityActorResolver;
import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.domain.UserNicknameHistory;
import io.github.herrcht.apps.iam.exception.*;
import io.github.herrcht.apps.iam.repository.RoleRepository;
import io.github.herrcht.apps.iam.repository.UserNicknameHistoryRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.iam.web.dto.ChangeNickname;
import io.github.herrcht.apps.iam.web.dto.NicknameHistoryResponse;
import io.github.herrcht.apps.iam.web.dto.UserProfileResponse;
import io.github.herrcht.apps.shared.config.ServerProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final ServerProperties serverProperties;
    private final SessionService sessionService;
    private final UserNicknameHistoryRepository nicknameHistoryRepository;

    private static final java.time.Period NICKNAME_QUARANTINE_PERIOD = java.time.Period.ofMonths(3);
    private static final java.time.Duration SELF_NICKNAME_COOLDOWN = java.time.Duration.ofDays(7);

    // --- Autoatendimento do próprio jogador ---
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        User user = findUserOrThrow(userId);
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime nextAllowedAt = nicknameHistoryRepository
                .findFirstByUserIdAndAdministrativeFalseOrderByChangedAtDesc(userId)
                .map(last -> last.getChangedAt().plus(SELF_NICKNAME_COOLDOWN))
                .filter(next -> next.isAfter(now))
                .orElse(null);

        return UserProfileResponse.from(user, nextAllowedAt);
    }

    @Transactional
    public UserProfileResponse changeNickname(UUID userId, ChangeNickname request) {
        User user = findUserOrThrow(userId);
        return applyNicknameChange(user, request.nickname(), false);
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
        return createUser(nickname, email, rawPassword, roleId, null);
    }

    @Transactional
    public UserProfileResponse createUser(
            String nickname,
            String email,
            String rawPassword,
            UUID roleId,
            String preferredLanguage
    ) {

        String normalizedNickname = nickname.trim();
        String normalizedEmail = (email == null || email.trim().isEmpty())
                ? null
                : email.trim().toLowerCase(java.util.Locale.ROOT);

        if (normalizedEmail != null && userRepository.existsByEmail(normalizedEmail)) {
            log.warn("Iam audit [USER_CREATE_REJECTED]: actor={}, reason=EMAIL_ALREADY_IN_USE",
                    SecurityActorResolver.currentActor());
            throw new EmailAlreadyInUseException();
        }
        if (userRepository.existsByNicknameIgnoreCase(normalizedNickname)) {
            log.warn("Iam audit [USER_CREATE_REJECTED]: actor={}, nickname=\"{}\", reason=NICKNAME_ALREADY_IN_USE",
                    SecurityActorResolver.currentActor(), sanitizeForLog(normalizedNickname));
            throw new NicknameAlreadyInUseException();
        }

        Role resolvedRole = resolveRoleForAssignment(roleId);

        String canonicalLanguage = (preferredLanguage == null || preferredLanguage.isBlank())
                ? null
                : java.util.Locale.forLanguageTag(preferredLanguage.trim()).toLanguageTag();

        User user = User.builder()
                .nickname(normalizedNickname)
                .email(normalizedEmail)
                .emailVerified(false)
                .preferredLanguage(canonicalLanguage)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(resolvedRole)
                .build();

        User saved = userRepository.save(user);
        log.info("Iam audit [USER_CREATED]: actor={}, userId={}, nickname=\"{}\", role={}",
                SecurityActorResolver.currentActor(), saved.getId(), sanitizeForLog(saved.getNickname()),
                resolvedRole == null ? "PLAYER" : resolvedRole.getCode());
        return UserProfileResponse.from(saved);
    }

    @Transactional
    public UserProfileResponse assignRole(UUID targetUserId, UUID roleId) {
        User user = findUserOrThrow(targetUserId);
        String previousRole = user.getRole() == null ? "PLAYER" : user.getRole().getCode();
        Role resolvedRole = resolveRoleForAssignment(roleId);

        user.setRole(resolvedRole);
        User saved = userRepository.save(user);

        // Revoga sessões ativas para que novas permissões/restrições entrem em vigor imediatamente
        sessionService.revokeAllByUserId(saved.getId(), "ROLE_CHANGED");
        log.info("Iam audit [USER_ROLE_ASSIGNED]: actor={}, targetUserId={}, fromRole={}, toRole={}",
                SecurityActorResolver.currentActor(), saved.getId(), previousRole, resolvedRole == null ? "PLAYER" : resolvedRole.getCode());

        return UserProfileResponse.from(saved);
    }

    @Transactional
    public UserProfileResponse adminChangeNickname(UUID targetUserId, String newNickname) {
        if (!serverProperties.getAdmin().isUserRenameEnabled()) {
            log.warn("Iam audit [ADMIN_USER_RENAME_BLOCKED]: actor={}, targetUserId={}, reason=FEATURE_DISABLED",
                    SecurityActorResolver.currentActor(), targetUserId);
            throw new AdminFeatureDisabledException();
        }
        User user = findUserOrThrow(targetUserId);
        return applyNicknameChange(user, newNickname, true);
    }

    @Transactional
    public void adminResetPassword(UUID targetUserId, String newRawPassword) {
        if (!serverProperties.getAdmin().isUserPasswordResetEnabled()) {
            log.warn("Iam audit [ADMIN_PASSWORD_RESET_BLOCKED]: actor={}, targetUserId={}, reason=FEATURE_DISABLED",
                    SecurityActorResolver.currentActor(), targetUserId);
            throw new AdminFeatureDisabledException();
        }
        User user = findUserOrThrow(targetUserId);
        user.setPasswordHash(passwordEncoder.encode(newRawPassword));
        userRepository.save(user);

        // Derruba sessões ativas comprometidas/antigas após reset de senha
        sessionService.revokeAllByUserId(user.getId(), "ADMIN_PASSWORD_RESET");
        log.info("Iam audit [USER_PASSWORD_RESET]: actor={}, targetUserId={}",
                SecurityActorResolver.currentActor(), user.getId());
    }

    @Transactional
    public void deleteUser(UUID targetUserId) {
        if (!serverProperties.getAdmin().isUserDeleteEnabled()) {
            log.warn("Iam audit [ADMIN_USER_DELETE_BLOCKED]: actor={}, targetUserId={}, reason=FEATURE_DISABLED",
                    SecurityActorResolver.currentActor(), targetUserId);
            throw new AdminFeatureDisabledException();
        }
        User user = findUserOrThrow(targetUserId);
        if (isAdminUser(user)) {
            log.warn("Iam audit [ADMIN_USER_DELETE_BLOCKED]: actor={}, targetUserId={}, reason=ADMIN_PROTECTED",
                    SecurityActorResolver.currentActor(), targetUserId);
            throw new AdminUserDeletionForbiddenException();
        }

        String email = user.getEmail();
        String deletedNickname = sanitizeForLog(user.getNickname());
        userRepository.delete(user);
        sessionService.revokeAllByUserId(targetUserId, "ACCOUNT_DELETED");
        log.info("Iam audit [USER_DELETED]: actor={}, targetUserId={}, nickname=\"{}\"",
                SecurityActorResolver.currentActor(), targetUserId, deletedNickname);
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

    @Transactional(readOnly = true)
    public List<NicknameHistoryResponse> getNicknameHistory(UUID userId) {
        findUserOrThrow(userId);
        return nicknameHistoryRepository.findAllByUserIdOrderByChangedAtDesc(userId).stream()
                .map(NicknameHistoryResponse::from)
                .toList();
    }

    @Transactional
    public UserProfileResponse changePreferredLanguage(UUID userId, String rawLanguage) {
        User user = findUserOrThrow(userId);
        String canonical = (rawLanguage == null || rawLanguage.isBlank())
                ? null
                : java.util.Locale.forLanguageTag(rawLanguage.trim()).toLanguageTag();

        user.setPreferredLanguage(canonical);
        User saved = userRepository.save(user);
        log.info("Iam audit [USER_LANGUAGE_CHANGED]: actor={}, targetUserId={}, preferredLanguage={}",
                SecurityActorResolver.currentActor(), saved.getId(), canonical);

        return getProfile(saved.getId());
    }

    private UserProfileResponse applyNicknameChange(User user, String rawNickname, boolean administrative) {
        String normalizedNickname = rawNickname.trim();
        String currentNickname = user.getNickname();

        if (currentNickname.equals(normalizedNickname)) {
            return UserProfileResponse.from(user);
        }

        OffsetDateTime now = OffsetDateTime.now();

        // 1. Cooldown de 7 dias apenas para troca feita pelo próprio jogador (admin bypassa)
        if (!administrative) {
            nicknameHistoryRepository.findFirstByUserIdAndAdministrativeFalseOrderByChangedAtDesc(user.getId())
                    .ifPresent(lastChange -> {
                        OffsetDateTime nextAllowedAt = lastChange.getChangedAt().plus(SELF_NICKNAME_COOLDOWN);
                        if (now.isBefore(nextAllowedAt)) {
                            log.warn("Iam audit [NICKNAME_CHANGE_REJECTED]: actor={}, targetUserId={}, reason=COOLDOWN_ACTIVE, nextAllowedAt={}",
                                    SecurityActorResolver.currentActor(), user.getId(), nextAllowedAt);
                            throw new NicknameChangeCooldownException(
                                    "You can change your nickname again after " + nextAllowedAt + "."
                            );
                        }
                    });
        }

        // 2. Verifica se outro jogador usa o nickname (case-insensitive)
        if (!currentNickname.equalsIgnoreCase(normalizedNickname)
                && userRepository.existsByNicknameIgnoreCase(normalizedNickname)) {
            log.warn("Iam audit [NICKNAME_CHANGE_REJECTED]: actor={}, targetUserId={}, requestedNickname=\"{}\", reason=NICKNAME_ALREADY_IN_USE",
                    SecurityActorResolver.currentActor(), user.getId(), sanitizeForLog(normalizedNickname));
            throw new NicknameAlreadyInUseException();
        }

        // 3. Verifica se o nickname está em quarentena (3 meses)
        if (!currentNickname.equalsIgnoreCase(normalizedNickname)
                && nicknameHistoryRepository.existsByOldNicknameIgnoreCaseAndQuarantineUntilAfter(normalizedNickname, now)) {
            log.warn("Iam audit [NICKNAME_CHANGE_REJECTED]: actor={}, targetUserId={}, requestedNickname=\"{}\", reason=NICKNAME_IN_QUARANTINE",
                    SecurityActorResolver.currentActor(), user.getId(), sanitizeForLog(normalizedNickname));
            throw new NicknameInQuarantineException(
                    "The nickname '" + normalizedNickname + "' is currently in quarantine."
            );
        }

        // 4. Salva histórico e coloca o nickname anterior em quarentena por 3 meses
        nicknameHistoryRepository.save(UserNicknameHistory.builder()
                .userId(user.getId())
                .oldNickname(currentNickname)
                .newNickname(normalizedNickname)
                .administrative(administrative)
                .changedAt(now)
                .quarantineUntil(now.plus(NICKNAME_QUARANTINE_PERIOD))
                .build());

        user.setNickname(normalizedNickname);
        User saved = userRepository.save(user);
        String event = administrative ? "ADMIN_USER_NICKNAME_CHANGED" : "USER_NICKNAME_CHANGED";
        log.info("Iam audit [{}]: actor={}, targetUserId={}, oldNickname=\"{}\", newNickname=\"{}\"",
                event, SecurityActorResolver.currentActor(), saved.getId(),
                sanitizeForLog(currentNickname), sanitizeForLog(normalizedNickname));

        OffsetDateTime nextAllowedAt = !administrative
                ? now.plus(SELF_NICKNAME_COOLDOWN)
                : nicknameHistoryRepository
                .findFirstByUserIdAndAdministrativeFalseOrderByChangedAtDesc(user.getId())
                .map(last -> last.getChangedAt().plus(SELF_NICKNAME_COOLDOWN))
                .filter(next -> next.isAfter(now))
                .orElse(null);
        return UserProfileResponse.from(saved, nextAllowedAt);
    }

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n\\t]", " ");
    }
}