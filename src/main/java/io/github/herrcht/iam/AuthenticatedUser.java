package io.github.herrcht.iam;

import io.github.herrcht.iam.domain.Role;
import io.github.herrcht.iam.domain.User;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.*;

@Getter
public class AuthenticatedUser implements UserDetails {

    public static final String DEFAULT_ROLE_CODE = "PLAYER";

    private final UUID id;
    private final String nickname;
    private final String email;
    private final String password;
    private final String roleCode;
    private final Set<Permission> permissions;
    private final List<GrantedAuthority> authorities;

    public AuthenticatedUser(User entity) {
        this.id = entity.getId();
        this.nickname = entity.getNickname();
        this.email = entity.getEmail();
        this.password = entity.getPasswordHash();

        Role role = entity.getRole();
        this.roleCode = (role != null && role.getCode() != null && !role.getCode().isBlank())
                ? role.getCode()
                : DEFAULT_ROLE_CODE;

        Set<Permission> rawPermissions = (role != null && role.getPermissions() != null)
                ? role.getPermissions()
                : Set.of();

        this.permissions = resolveEffectivePermissions(this.roleCode, rawPermissions);

        List<GrantedAuthority> builtAuthorities = new ArrayList<>(this.permissions.size());
        for (Permission permission : this.permissions) {
            builtAuthorities.add(new SimpleGrantedAuthority(permission.name()));
        }
        this.authorities = Collections.unmodifiableList(builtAuthorities);
    }

    public static Set<Permission> resolveEffectivePermissions(String roleCode, Set<Permission> assignedPermissions) {
        EnumSet<Permission> effective = EnumSet.noneOf(Permission.class);
        if (assignedPermissions != null) {
            effective.addAll(assignedPermissions);
        }

        // Fallback quando user.role == null
        if (effective.isEmpty() && DEFAULT_ROLE_CODE.equals(roleCode)) {
            effective.add(Permission.ROLE_PLAYER);
        }

        // ROLE_ADMIN equivale a todas as permissões do sistema
        if (effective.contains(Permission.ROLE_ADMIN)) {
            effective.addAll(EnumSet.allOf(Permission.class));
            effective.remove(Permission.ROLE_PLAYER);
            effective.remove(Permission.ROLE_MODERATOR);
        }

        return Collections.unmodifiableSet(effective);
    }

    public boolean hasPermission(Permission permission) {
        return permissions.contains(permission);
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}