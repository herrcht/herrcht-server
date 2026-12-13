package io.github.herrcht.iam.service;

import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.moderation.AccountSessionRevoker;
import lombok.RequiredArgsConstructor;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class IamSessionRevokerAdapter implements AccountSessionRevoker {

    private final UserRepository userRepository;
    private final FindByIndexNameSessionRepository<? extends Session> sessionRepository;

    @Override
    public void revokeAllSessionsForUser(UUID userId) {
        userRepository.findById(userId).ifPresent(user -> {
            var sessions = sessionRepository.findByPrincipalName(user.getEmail());
            sessions.keySet().forEach(sessionRepository::deleteById);
        });
    }
}