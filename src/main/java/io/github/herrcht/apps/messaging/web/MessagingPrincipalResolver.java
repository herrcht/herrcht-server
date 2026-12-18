package io.github.herrcht.apps.messaging.web;

import io.github.herrcht.apps.messaging.exception.MessagingDomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import io.github.herrcht.apps.shared.integration.UserIdentityLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class MessagingPrincipalResolver {

    private final UserIdentityLookup userLookup;

    public UUID requireUserId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated() || authentication.getName() == null) {
            throw new MessagingDomainException(ErrorCode.UNAUTHENTICATED);
        }

        String principalName = authentication.getName();
        try {
            return UUID.fromString(principalName);
        } catch (IllegalArgumentException ignored) {
            return userLookup.findByEmail(principalName)
                    .map(UserIdentityLookup.UserSummary::id)
                    .orElseThrow(() -> new MessagingDomainException(ErrorCode.UNAUTHENTICATED));
        }
    }

    public boolean hasAuthority(Authentication authentication, String authority) {
        if (authentication == null || authentication.getAuthorities() == null) {
            return false;
        }
        for (GrantedAuthority ga : authentication.getAuthorities()) {
            if (authority.equals(ga.getAuthority()) || "ROLE_ADMIN".equals(ga.getAuthority())) {
                return true;
            }
        }
        return false;
    }
}