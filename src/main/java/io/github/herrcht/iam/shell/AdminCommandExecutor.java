package io.github.herrcht.iam.shell;

import io.github.herrcht.iam.Permission;
import io.github.herrcht.iam.SecurityActorResolver;
import io.github.herrcht.iam.domain.Role;
import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.exception.RoleNotFoundException;
import io.github.herrcht.iam.exception.UserNotFoundException;
import io.github.herrcht.iam.repository.RoleRepository;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.iam.service.RoleService;
import io.github.herrcht.iam.service.SessionService;
import io.github.herrcht.iam.service.UserService;
import io.github.herrcht.iam.shell.AdminCommandModels.AdminCommandRequest;
import io.github.herrcht.iam.shell.AdminCommandModels.AdminCommandResult;
import io.github.herrcht.iam.web.dto.RoleResponse;
import io.github.herrcht.iam.web.dto.SessionResponse;
import io.github.herrcht.iam.web.dto.UserProfileResponse;
import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.validation.NamingRules;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminCommandExecutor {

    private final UserService userService;
    private final RoleService roleService;
    private final SessionService sessionService;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;

    public AdminCommandResult execute(AdminCommandRequest request) {
        String resource = request.resource().toLowerCase(Locale.ROOT);
        String action = request.action().toLowerCase(Locale.ROOT);
        String actor = SecurityActorResolver.currentActor();
        List<String> sanitizedArgs = sanitizeArgs(resource, action, request.args());
        Map<String, String> sanitizedOptions = sanitizeOptions(request.options());

        try {
            AdminCommandResult result = switch (resource) {
                case "user" -> executeUserCommand(action, request.args(), request.options());
                case "role" -> executeRoleCommand(action, request.args(), request.options());
                case "session" -> executeSessionCommand(action, request.args(), request.options());
                default -> AdminCommandResult.error("Unknown resource: " + resource + ". Expected: user, role, session.");
            };

            if (result.success()) {
                log.info("Shell audit [ADMIN_SHELL_COMMAND]: actor={}, resource={}, action={}, args={}, options={}",
                        actor, resource, action, sanitizedArgs, sanitizedOptions);
            } else {
                log.warn("Shell audit [ADMIN_SHELL_COMMAND_FAILED]: actor={}, resource={}, action={}, args={}, options={}, reason={}",
                        actor, resource, action, sanitizedArgs, sanitizedOptions, result.message());
            }
            return result;
        } catch (DomainException ex) {
            log.warn("Shell audit [ADMIN_SHELL_COMMAND_FAILED]: actor={}, resource={}, action={}, args={}, options={}, code={}",
                    actor, resource, action, sanitizedArgs, sanitizedOptions, ex.getErrorCode().name());
            return AdminCommandResult.error("[" + ex.getErrorCode().name() + "] " + ex.getMessage());
        } catch (IllegalArgumentException ex) {
            log.warn("Shell audit [ADMIN_SHELL_COMMAND_FAILED]: actor={}, resource={}, action={}, args={}, options={}, reason=VALIDATION_ERROR",
                    actor, resource, action, sanitizedArgs, sanitizedOptions);
            return AdminCommandResult.error("Validation error: " + ex.getMessage());
        }
    }

    private List<String> sanitizeArgs(String resource, String action, List<String> args) {
        if (args == null || args.isEmpty()) {
            return List.of();
        }
        if ("user".equals(resource) && "reset-password".equals(action) && args.size() >= 2) {
            return List.of(args.get(0), "***");
        }
        return args;
    }

    private Map<String, String> sanitizeOptions(Map<String, String> options) {
        if (options == null || options.isEmpty()) {
            return Map.of();
        }
        Map<String, String> sanitized = new LinkedHashMap<>();
        options.forEach((key, value) -> {
            String lowerKey = key.toLowerCase(Locale.ROOT);
            if (lowerKey.contains("password") || lowerKey.contains("token") || lowerKey.contains("secret")) {
                sanitized.put(key, "***");
            } else {
                sanitized.put(key, value);
            }
        });
        return sanitized;
    }

    // =========================================================================
    // USER COMMANDS
    // =========================================================================

    private AdminCommandResult executeUserCommand(String action, List<String> args, Map<String, String> options) {
        return switch (action) {
            case "list" -> {
                String query = options.get("query");
                int page = parseIntOption(options, "page", 0);
                int size = parseIntOption(options, "size", 20);
                Page<UserProfileResponse> result = userService.listUsers(
                        query,
                        PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))
                );
                yield AdminCommandResult.ok(
                        "Found " + result.getTotalElements() + " user(s) (page " + (page + 1) + "/" + Math.max(1, result.getTotalPages()) + ").",
                        result.getContent()
                );
            }
            case "get" -> {
                UUID userId = resolveUserId(requireArg(args, 0, "user get <email|userId>"));
                UserProfileResponse profile = userService.getUser(userId);
                yield AdminCommandResult.ok("User details retrieved.", profile);
            }
            case "create" -> {
                String nickname = requireOption(options, "nickname", "user create --nickname <nick> --email <email> --password <pass> [--role <code|id>]");
                String email = requireOption(options, "email", "user create --nickname <nick> --email <email> --password <pass> [--role <code|id>]");
                String password = requireOption(options, "password", "user create --nickname <nick> --email <email> --password <pass> [--role <code|id>]");
                validateNicknameAndPassword(nickname, password);

                UUID roleId = options.containsKey("role") ? resolveRoleId(options.get("role")) : null;
                UserProfileResponse created = userService.createUser(nickname, email, password, roleId);
                yield AdminCommandResult.ok("User created successfully: " + created.nickname() + " (" + created.role() + ").", created);
            }
            case "role" -> {
                if (args.size() < 2) {
                    throw new IllegalArgumentException("Usage: user role <email|userId> <roleCode|roleId|NONE>");
                }
                UUID userId = resolveUserId(args.get(0));
                String roleTarget = args.get(1).trim();
                UUID roleId = "NONE".equalsIgnoreCase(roleTarget) ? null : resolveRoleId(roleTarget);

                UserProfileResponse updated = userService.assignRole(userId, roleId);
                yield AdminCommandResult.ok(
                        "Assigned role " + updated.role() + " to " + updated.nickname() + " (active sessions revoked).",
                        updated
                );
            }
            case "rename" -> {
                if (args.size() < 2) {
                    throw new IllegalArgumentException("Usage: user rename <email|userId> <newNickname>");
                }
                UUID userId = resolveUserId(args.get(0));
                String newNickname = args.get(1);
                validateNickname(newNickname);

                UserProfileResponse updated = userService.adminChangeNickname(userId, newNickname);
                yield AdminCommandResult.ok("Nickname updated to " + updated.nickname() + ".", updated);
            }
            case "reset-password" -> {
                if (args.size() < 2) {
                    throw new IllegalArgumentException("Usage: user reset-password <email|userId> <newPassword>");
                }
                UUID userId = resolveUserId(args.get(0));
                String newPassword = args.get(1);
                validatePassword(newPassword);

                userService.adminResetPassword(userId, newPassword);
                yield AdminCommandResult.ok("Password reset successfully (active sessions revoked).", null);
            }
            case "delete" -> {
                UUID userId = resolveUserId(requireArg(args, 0, "user delete <email|userId>"));
                userService.deleteUser(userId);
                yield AdminCommandResult.ok("User account deleted and active sessions revoked.", null);
            }
            default -> AdminCommandResult.error(
                    "Unknown user action: " + action + ". Expected: list, get, create, role, rename, reset-password, delete."
            );
        };
    }

    // =========================================================================
    // ROLE COMMANDS
    // =========================================================================

    private AdminCommandResult executeRoleCommand(String action, List<String> args, Map<String, String> options) {
        return switch (action) {
            case "list" -> {
                List<RoleResponse> roles = roleService.listAllRoles().stream()
                        .map(RoleResponse::from)
                        .toList();
                yield AdminCommandResult.ok("Found " + roles.size() + " role(s).", roles);
            }
            case "get" -> {
                UUID roleId = resolveRoleId(requireArg(args, 0, "role get <roleCode|roleId>"));
                RoleResponse role = RoleResponse.from(roleService.getRoleById(roleId));
                yield AdminCommandResult.ok("Role details retrieved.", role);
            }
            case "permissions" -> {
                List<String> permissions = roleService.listAssignablePermissions().stream()
                        .map(Permission::name)
                        .toList();
                yield AdminCommandResult.ok("Assignable permissions (" + permissions.size() + ").", permissions);
            }
            case "create" -> {
                String code = requireOption(options, "code", "role create --code <CODE> --name <Name> [--description <desc>] [--priority <int>] [--permissions <P1,P2>]");
                String name = requireOption(options, "name", "role create --code <CODE> --name <Name> [--description <desc>] [--priority <int>] [--permissions <P1,P2>]");
                validateRoleCode(code);

                String description = options.get("description");
                int priority = parseIntOption(options, "priority", 10);
                Set<Permission> permissions = parsePermissionsOption(options.get("permissions"));

                Role created = roleService.createRole(code, name, description, priority, permissions);
                yield AdminCommandResult.ok("Role created: " + created.getCode(), RoleResponse.from(created));
            }
            case "update" -> {
                UUID roleId = resolveRoleId(requireArg(args, 0, "role update <roleCode|roleId> --name <Name> [--description <desc>] [--priority <int>] [--permissions <P1,P2>]"));
                Role existing = roleService.getRoleById(roleId);

                String name = options.getOrDefault("name", existing.getName());
                String description = options.containsKey("description") ? options.get("description") : existing.getDescription();
                int priority = parseIntOption(options, "priority", existing.getPriority());
                Set<Permission> permissions = options.containsKey("permissions")
                        ? parsePermissionsOption(options.get("permissions"))
                        : existing.getPermissions();

                Role updated = roleService.updateRole(roleId, name, description, priority, permissions);
                yield AdminCommandResult.ok("Role updated: " + updated.getCode(), RoleResponse.from(updated));
            }
            case "delete" -> {
                UUID roleId = resolveRoleId(requireArg(args, 0, "role delete <roleCode|roleId>"));
                roleService.deleteRole(roleId);
                yield AdminCommandResult.ok("Role deleted successfully.", null);
            }
            default -> AdminCommandResult.error(
                    "Unknown role action: " + action + ". Expected: list, get, permissions, create, update, delete."
            );
        };
    }

    // =========================================================================
    // SESSION COMMANDS
    // =========================================================================

    private AdminCommandResult executeSessionCommand(String action, List<String> args, Map<String, String> options) {
        return switch (action) {
            case "list" -> {
                UUID userId = resolveUserId(requireArg(args, 0, "session list <email|userId>"));
                List<SessionResponse> sessions = sessionService.listUserSessions(userId).stream()
                        .map(SessionResponse::from)
                        .toList();
                yield AdminCommandResult.ok("Found " + sessions.size() + " active session(s).", sessions);
            }
            case "revoke" -> {
                UUID userId = resolveUserId(requireArg(args, 0, "session revoke <email|userId> [--session <sessionId>]"));
                String specificSessionId = options.get("session");
                if (specificSessionId != null && !specificSessionId.isBlank()) {
                    User target = userRepository.findById(userId).orElseThrow(UserNotFoundException::new);
                    sessionService.revokeOwnSession(target.getEmail(), specificSessionId.trim());
                    yield AdminCommandResult.ok("Session " + specificSessionId.trim() + " revoked.", Map.of("revokedCount", 1));
                }
                int revokedCount = sessionService.revokeAllUserSessions(userId);
                yield AdminCommandResult.ok("Revoked " + revokedCount + " active session(s).", Map.of("revokedCount", revokedCount));
            }
            default -> AdminCommandResult.error(
                    "Unknown session action: " + action + ". Expected: list, revoke."
            );
        };
    }

    // =========================================================================
    // HELPERS & VALIDATION
    // =========================================================================

    private UUID resolveUserId(String identifier) {
        String trimmed = identifier.trim();
        try {
            return UUID.fromString(trimmed);
        } catch (IllegalArgumentException ignored) {
            return userRepository.findByEmail(trimmed.toLowerCase(Locale.ROOT))
                    .map(User::getId)
                    .orElseThrow(UserNotFoundException::new);
        }
    }

    private UUID resolveRoleId(String identifier) {
        String trimmed = identifier.trim();
        try {
            return UUID.fromString(trimmed);
        } catch (IllegalArgumentException ignored) {
            return roleRepository.findByCode(trimmed.toUpperCase(Locale.ROOT))
                    .map(Role::getId)
                    .orElseThrow(RoleNotFoundException::new);
        }
    }

    private Set<Permission> parsePermissionsOption(String raw) {
        if (raw == null || raw.isBlank()) {
            return EnumSet.noneOf(Permission.class);
        }
        EnumSet<Permission> parsed = EnumSet.noneOf(Permission.class);
        for (String token : raw.split(",")) {
            String clean = token.trim().toUpperCase(Locale.ROOT);
            if (!clean.isEmpty()) {
                try {
                    parsed.add(Permission.valueOf(clean));
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException(
                            "Invalid permission '" + clean + "'. Valid values: " + Arrays.toString(Permission.values())
                    );
                }
            }
        }
        return parsed;
    }

    private void validateNicknameAndPassword(String nickname, String password) {
        validateNickname(nickname);
        validatePassword(password);
    }

    private void validateNickname(String nickname) {
        String trimmed = nickname == null ? "" : nickname.trim();
        if (trimmed.length() < NamingRules.NICKNAME_MIN_LENGTH
                || trimmed.length() > NamingRules.NICKNAME_MAX_LENGTH
                || !NamingRules.NICKNAME_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Nickname must be 3 to 50 characters long and contain only letters, numbers, single spaces, underscores, or hyphens.");
        }
    }

    private void validatePassword(String password) {
        if (password == null
                || password.length() < NamingRules.PASSWORD_MIN_LENGTH
                || password.length() > NamingRules.PASSWORD_MAX_LENGTH) {
            throw new IllegalArgumentException("Password must be " + NamingRules.PASSWORD_MIN_LENGTH + " to " + NamingRules.PASSWORD_MAX_LENGTH + " characters long.");
        }
        for (int i = 0; i < password.length(); i++) {
            if (Character.isISOControl(password.charAt(i))) {
                throw new IllegalArgumentException("Password must not contain control characters.");
            }
        }
    }

    private void validateRoleCode(String code) {
        String trimmed = code == null ? "" : code.trim();
        if (trimmed.length() < NamingRules.ROLE_CODE_MIN_LENGTH
                || trimmed.length() > NamingRules.ROLE_CODE_MAX_LENGTH
                || !NamingRules.ROLE_CODE_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Role code must be 3 to 50 characters long, start with a letter, and contain only letters, numbers, or underscores.");
        }
    }

    private String requireArg(List<String> args, int index, String usage) {
        if (args.size() <= index || args.get(index).isBlank()) {
            throw new IllegalArgumentException("Usage: " + usage);
        }
        return args.get(index).trim();
    }

    private String requireOption(Map<String, String> options, String key, String usage) {
        String value = options.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing required option --" + key + ". Usage: " + usage);
        }
        return value;
    }

    private int parseIntOption(Map<String, String> options, String key, int defaultValue) {
        String raw = options.get(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Option --" + key + " must be an integer.");
        }
    }
}