package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.SecurityActorResolver;
import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.exception.RoleCodeAlreadyInUseException;
import io.github.herrcht.apps.iam.exception.RoleInUseException;
import io.github.herrcht.apps.iam.exception.RoleNotFoundException;
import io.github.herrcht.apps.iam.exception.SystemRoleModificationForbiddenException;
import io.github.herrcht.apps.iam.repository.RoleRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class RoleService {

    private static final Set<Permission> CONSOLIDATION_PERMISSIONS = EnumSet.of(
            Permission.ROLE_PLAYER,
            Permission.ROLE_MODERATOR,
            Permission.ROLE_ADMIN
    );

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<Role> listAllRoles() {
        return roleRepository.findAll(Sort.by(Sort.Order.desc("priority"), Sort.Order.asc("code")));
    }

    @Transactional(readOnly = true)
    public Role getRoleById(UUID roleId) {
        return roleRepository.findById(roleId)
                .orElseThrow(RoleNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public List<Permission> listAssignablePermissions() {
        return Arrays.stream(Permission.values())
                .filter(p -> !CONSOLIDATION_PERMISSIONS.contains(p))
                .toList();
    }

    @Transactional
    public Role createRole(String rawCode, String name, String description, int priority, Set<Permission> permissions) {
        String normalizedCode = normalizeCode(rawCode);
        if (roleRepository.existsByCode(normalizedCode)) {
            log.warn("Iam audit [ROLE_CREATE_REJECTED]: actor={}, code={}, reason=ROLE_CODE_ALREADY_IN_USE",
                    SecurityActorResolver.currentActor(), sanitizeForLog(normalizedCode));
            throw new RoleCodeAlreadyInUseException();
        }

        Set<Permission> sanitizedPermissions = sanitizeCustomRolePermissions(permissions);

        Role role = Role.builder()
                .code(normalizedCode)
                .name(name.trim())
                .description(description != null ? description.trim() : null)
                .system(false)
                .priority(priority)
                .permissions(sanitizedPermissions)
                .build();

        Role saved = roleRepository.save(role);
        log.info("Iam audit [ROLE_CREATED]: actor={}, roleId={}, code={}, priority={}, permissions={}",
                SecurityActorResolver.currentActor(), saved.getId(), saved.getCode(), saved.getPriority(), saved.getPermissions());
        return saved;
    }

    @Transactional
    public Role updateRole(UUID roleId, String name, String description, int priority, Set<Permission> permissions) {
        Role role = getRoleById(roleId);
        if (role.isSystem()) {
            log.warn("Iam audit [SYSTEM_ROLE_UPDATE_BLOCKED]: actor={}, roleId={}, code={}",
                    SecurityActorResolver.currentActor(), role.getId(), role.getCode());
            throw new SystemRoleModificationForbiddenException();
        }

        Set<Permission> sanitizedPermissions = sanitizeCustomRolePermissions(permissions);

        role.setName(name.trim());
        role.setDescription(description != null ? description.trim() : null);
        role.setPriority(priority);
        role.getPermissions().clear();
        role.getPermissions().addAll(sanitizedPermissions);

        Role saved = roleRepository.save(role);
        log.info("Iam audit [ROLE_UPDATED]: actor={}, roleId={}, code={}, priority={}, permissions={}",
                SecurityActorResolver.currentActor(), saved.getId(), saved.getCode(), saved.getPriority(), saved.getPermissions());
        return saved;
    }

    @Transactional
    public void deleteRole(UUID roleId) {
        Role role = getRoleById(roleId);
        if (role.isSystem()) {
            log.warn("Iam audit [SYSTEM_ROLE_DELETE_BLOCKED]: actor={}, roleId={}, code={}",
                    SecurityActorResolver.currentActor(), role.getId(), role.getCode());
            throw new SystemRoleModificationForbiddenException();
        }
        if (userRepository.existsByRoleId(roleId)) {
            log.warn("Iam audit [ROLE_DELETE_REJECTED]: actor={}, roleId={}, code={}, reason=ROLE_IN_USE",
                    SecurityActorResolver.currentActor(), role.getId(), role.getCode());
            throw new RoleInUseException();
        }
        roleRepository.delete(role);
        log.info("Iam audit [ROLE_DELETED]: actor={}, roleId={}, code={}",
                SecurityActorResolver.currentActor(), roleId, role.getCode());
    }

    private String normalizeCode(String rawCode) {
        return rawCode.trim().toUpperCase(Locale.ROOT);
    }

    private Set<Permission> sanitizeCustomRolePermissions(Set<Permission> permissions) {
        if (permissions == null || permissions.isEmpty()) {
            return EnumSet.noneOf(Permission.class);
        }
        EnumSet<Permission> copy = EnumSet.copyOf(permissions);
        copy.removeAll(CONSOLIDATION_PERMISSIONS);
        return copy;
    }

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n\\t]", " ");
    }
}