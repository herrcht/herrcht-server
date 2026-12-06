package io.github.herrcht.status.web.dto;

import java.time.Instant;

public record PingResponse(
        Long clientTimestamp,
        Instant serverReceivedAt
) {
}