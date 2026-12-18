package io.github.herrcht.apps.iam;

import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.shared.security.AuthenticatedActor;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.*;

@Getter
public class AuthenticatedUser implements UserDetails, AuthenticatedActor {

    public static final String DEFAULT_ROLE_CODE = "PLAYER";

    private final UUID id;
    private final String nickname;
    private final String email;
    private final boolean emailVerified;
    private final String password;
    private final String roleCode;
    private final Set<Permission> permissions;
    private final String preferredLanguage;
    private final List<GrantedAuthority> authorities;
    private static final long serialVersionUID = 1L;

    public AuthenticatedUser(User entity) {
        this.id = entity.getId();
        this.nickname = entity.getNickname();
        this.email = entity.getEmail();
        this.emailVerified = entity.isEmailVerified();
        this.password = entity.getPasswordHash();
        this.preferredLanguage = entity.getPreferredLanguage();

        Role role = entity.getRole();
        this.roleCode = (role != null && role.getCode() != null && !role.getCode().isBlank())
                ? role.getCode()
                : DEFAULT_ROLE_CODE;

        Set<Permission> rawPermissions = (role != null && role.getPermissions() != null)
                ? role.getPermissions()
                : Set.of();

        this.permissions = Permission.resolveEffectivePermissions(this.roleCode, rawPermissions);

        List<GrantedAuthority> builtAuthorities = new ArrayList<>(this.permissions.size());
        for (Permission permission : this.permissions) {
            builtAuthorities.add(new SimpleGrantedAuthority(permission.name()));
        }
        this.authorities = Collections.unmodifiableList(builtAuthorities);
    }

    public boolean hasPermission(Permission permission) {
        return permissions.contains(permission);
    }

    @Override
    public String getUsername() {
        return id.toString();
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