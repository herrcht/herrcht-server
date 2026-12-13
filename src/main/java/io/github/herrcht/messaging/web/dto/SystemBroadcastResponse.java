package io.github.herrcht.messaging.web.dto;

public record SystemBroadcastResponse(
        String targetScope,
        int deliveredCount
) {}