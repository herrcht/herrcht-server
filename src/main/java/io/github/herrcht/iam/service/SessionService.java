package io.github.herrcht.iam.service;

import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.exception.SessionNotFoundException;
import io.github.herrcht.iam.exception.UserNotFoundException;
import io.github.herrcht.iam.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

    private final FindByIndexNameSessionRepository<? extends Session> sessionRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<SessionSummary> listOwnSessions(String userEmail, String currentSessionId) {
        return listByPrincipalEmail(userEmail, currentSessionId);
    }

    @Transactional(readOnly = true)
    public List<SessionSummary> listUserSessions(UUID targetUserId) {
        User target = userRepository.findById(targetUserId)
                .orElseThrow(UserNotFoundException::new);
        return listByPrincipalEmail(target.getEmail(), null);
    }

    public void revokeOwnSession(String userEmail, String targetSessionId) {
        Map<String, ? extends Session> sessions = sessionRepository.findByPrincipalName(userEmail.trim().toLowerCase());
        if (!sessions.containsKey(targetSessionId)) {
            log.warn("Security audit [SESSION_REVOKE_REJECTED]: principal={}, reason=SESSION_NOT_FOUND",
                    principalReference(userEmail));
            throw new SessionNotFoundException();
        }
        sessionRepository.deleteById(targetSessionId);
        log.info("Security audit [SESSION_REVOKED]: principal={}, scope=single", principalReference(userEmail));
    }

    public int revokeAllOtherOwnSessions(String userEmail, String currentSessionId) {
        Map<String, ? extends Session> sessions = sessionRepository.findByPrincipalName(userEmail.trim().toLowerCase());
        int revoked = 0;
        for (String sessionId : sessions.keySet()) {
            if (!sessionId.equals(currentSessionId)) {
                sessionRepository.deleteById(sessionId);
                revoked++;
            }
        }
        log.info("Security audit [SESSIONS_REVOKED]: principal={}, scope=other, count={}",
                principalReference(userEmail), revoked);
        return revoked;
    }

    @Transactional(readOnly = true)
    public int revokeAllUserSessions(UUID targetUserId) {
        User target = userRepository.findById(targetUserId)
                .orElseThrow(UserNotFoundException::new);
        return revokeAllByPrincipalEmail(target.getEmail());
    }

    public int revokeAllByPrincipalEmail(String email) {
        Map<String, ? extends Session> sessions = sessionRepository.findByPrincipalName(email.trim().toLowerCase());
        int count = sessions.size();
        for (String sessionId : sessions.keySet()) {
            sessionRepository.deleteById(sessionId);
        }
        if (count > 0) {
            log.info("Security audit [SESSIONS_REVOKED]: principal={}, scope=all, count={}",
                    principalReference(email), count);
        }
        return count;
    }

    private String principalReference(String email) {
        return Integer.toHexString(email.trim().toLowerCase().hashCode());
    }

    private List<SessionSummary> listByPrincipalEmail(String email, String currentSessionId) {
        Map<String, ? extends Session> sessions = sessionRepository.findByPrincipalName(email.trim().toLowerCase());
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