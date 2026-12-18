package io.github.herrcht.apps.messaging.web.dto;

public record SystemBroadcastResponse(
        String targetScope,
        int deliveredCount
) {}