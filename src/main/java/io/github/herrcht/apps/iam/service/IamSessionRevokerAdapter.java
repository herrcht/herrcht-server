package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.moderation.AccountSessionRevoker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class IamSessionRevokerAdapter implements AccountSessionRevoker {

    private final ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionRepositoryProvider;

    @Override
    public void revokeAllSessionsForUser(UUID userId) {
        FindByIndexNameSessionRepository<? extends Session> repo = sessionRepositoryProvider.getIfAvailable();
        if (repo == null) {
            log.warn("Iam audit [SESSION_STORE_UNAVAILABLE]: operation=revokeAllSessionsForUser, userId={}", userId);
            return;
        }
        var sessions = repo.findByPrincipalName(userId.toString());
        int count = sessions.size();
        sessions.keySet().forEach(repo::deleteById);
        if (count > 0) {
            log.info("Iam audit [SESSIONS_REVOKED]: userId={}, reason=MODERATION_BAN, count={}", userId, count);
        }
    }
}