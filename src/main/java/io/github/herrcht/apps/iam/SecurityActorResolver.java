package io.github.herrcht.apps.iam;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityActorResolver {

    private SecurityActorResolver() {
    }

    public static String currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return "SYSTEM_OR_SHELL";
        }
        if (authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return user.getId().toString();
        }
        return authentication.getName();
    }
}