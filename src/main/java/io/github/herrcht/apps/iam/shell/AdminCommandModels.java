package io.github.herrcht.apps.iam.shell;

import java.util.List;
import java.util.Map;

public final class AdminCommandModels {

    private AdminCommandModels() {
    }

    public record AdminCommandRequest(
            String resource,
            String action,
            List<String> args,
            Map<String, String> options
    ) {}

    public record AdminCommandResult(
            boolean success,
            String message,
            Object data
    ) {
        public static AdminCommandResult ok(String message, Object data) {
            return new AdminCommandResult(true, message, data);
        }

        public static AdminCommandResult error(String message) {
            return new AdminCommandResult(false, message, null);
        }
    }
}