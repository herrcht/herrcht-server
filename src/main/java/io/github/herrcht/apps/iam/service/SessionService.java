package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.SecurityActorResolver;
import io.github.herrcht.apps.iam.exception.SessionNotFoundException;
import io.github.herrcht.apps.iam.exception.UserNotFoundException;
import io.github.herrcht.apps.iam.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class SessionService {

    private final ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionRepositoryProvider;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<SessionSummary> listOwnSessions(UUID userId, String currentSessionId) {
        return listByPrincipalId(userId, currentSessionId);
    }

    @Transactional(readOnly = true)
    public List<SessionSummary> listUserSessions(UUID targetUserId) {
        if (!userRepository.existsById(targetUserId)) {
            throw new UserNotFoundException();
        }
        return listByPrincipalId(targetUserId, null);
    }

    public void revokeOwnSession(UUID userId, String targetSessionId) {
        FindByIndexNameSessionRepository<? extends Session> repo = sessionRepositoryProvider.getIfAvailable();
        if (repo == null) {
            log.warn("Iam audit [SESSION_STORE_UNAVAILABLE]: actor={}, operation=revokeOwnSession",
                    SecurityActorResolver.currentActor());
            throw new SessionNotFoundException();
        }
        Map<String, ? extends Session> sessions = repo.findByPrincipalName(userId.toString());
        if (!sessions.containsKey(targetSessionId)) {
            log.warn("Iam audit [SESSION_REVOKE_REJECTED]: actor={}, userId={}, sessionPrefix={}, reason=SESSION_NOT_FOUND",
                    SecurityActorResolver.currentActor(), userId, sessionPrefix(targetSessionId));
            throw new SessionNotFoundException();
        }
        repo.deleteById(targetSessionId);
        log.info("Iam audit [SESSION_REVOKED]: actor={}, userId={}, sessionPrefix={}, scope=single",
                SecurityActorResolver.currentActor(), userId, sessionPrefix(targetSessionId));
    }

    public int revokeAllOtherOwnSessions(UUID userId, String currentSessionId) {
        FindByIndexNameSessionRepository<? extends Session> repo = sessionRepositoryProvider.getIfAvailable();
        if (repo == null) {
            log.warn("Iam audit [SESSION_STORE_UNAVAILABLE]: actor={}, operation=revokeAllOtherOwnSessions",
                    SecurityActorResolver.currentActor());
            return 0;
        }
        Map<String, ? extends Session> sessions = repo.findByPrincipalName(userId.toString());
        int revoked = 0;
        for (String sessionId : sessions.keySet()) {
            if (!sessionId.equals(currentSessionId)) {
                repo.deleteById(sessionId);
                revoked++;
            }
        }
        log.info("Iam audit [SESSIONS_REVOKED]: actor={}, userId={}, scope=other, count={}",
                SecurityActorResolver.currentActor(), userId, revoked);
        return revoked;
    }

    @Transactional(readOnly = true)
    public int revokeAllUserSessions(UUID targetUserId) {
        if (!userRepository.existsById(targetUserId)) {
            throw new UserNotFoundException();
        }
        return revokeAllByUserId(targetUserId, "ADMIN_OR_SHELL_REVOKE");
    }

    public int revokeAllByUserId(UUID targetUserId, String reason) {
        FindByIndexNameSessionRepository<? extends Session> repo = sessionRepositoryProvider.getIfAvailable();
        if (repo == null) {
            log.warn("Iam audit [SESSION_STORE_UNAVAILABLE]: actor={}, targetUserId={}, operation=revokeAllByUserId",
                    SecurityActorResolver.currentActor(), targetUserId);
            return 0;
        }
        Map<String, ? extends Session> sessions = repo.findByPrincipalName(targetUserId.toString());
        int count = sessions.size();
        for (String sessionId : sessions.keySet()) {
            repo.deleteById(sessionId);
        }
        if (count > 0) {
            log.info("Iam audit [SESSIONS_REVOKED]: actor={}, targetUserId={}, reason={}, scope=all, count={}",
                    SecurityActorResolver.currentActor(), targetUserId, reason, count);
        }
        return count;
    }

    private static String sessionPrefix(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return "none";
        }
        return sessionId.length() <= 8 ? sessionId : sessionId.substring(0, 8) + "...";
    }

    private List<SessionSummary> listByPrincipalId(UUID userId, String currentSessionId) {
        FindByIndexNameSessionRepository<? extends Session> repo = sessionRepositoryProvider.getIfAvailable();
        if (repo == null) {
            return List.of();
        }
        Map<String, ? extends Session> sessions = repo.findByPrincipalName(userId.toString());
        return sessions.values().stream()
                .filter(session -> !session.isExpired())
                .map(session -> new SessionSummary(
                        session.getId(),
                        session.getCreationTime(),
                        session.getLastAccessedTime(),
                        session.getMaxInactiveInterval().getSeconds(),
                        session.getId().equals(currentSessionId)
                ))
                .sorted(Comparator.comparing(SessionSummary::lastAccessedTime).reversed())
                .toList();
    }

    public record SessionSummary(
            String sessionId,
            Instant creationTime,
            Instant lastAccessedTime,
            long maxInactiveIntervalSeconds,
            boolean current
    ) {
    }
}