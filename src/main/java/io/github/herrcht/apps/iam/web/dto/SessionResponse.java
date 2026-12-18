package io.github.herrcht.apps.iam.web.dto;

import io.github.herrcht.apps.iam.service.SessionService.SessionSummary;

import java.time.Instant;

public record SessionResponse(
        String sessionId,
        Instant creationTime,
        Instant lastAccessedTime,
        long maxInactiveIntervalSeconds,
        boolean current
) {
    public static SessionResponse from(SessionSummary summary) {
        return new SessionResponse(
                summary.sessionId(),
                summary.creationTime(),
                summary.lastAccessedTime(),
                summary.maxInactiveIntervalSeconds(),
                summary.current()
        );
    }
}