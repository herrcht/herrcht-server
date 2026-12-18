package io.github.herrcht.apps.shared.security;

import java.util.UUID;

public interface AuthenticatedActor {

    UUID getId();

    String getNickname();

    String getEmail();
}