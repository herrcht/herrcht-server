package io.github.herrcht.apps.iam.shell;

import io.github.herrcht.apps.iam.shell.AdminCommandModels.AdminCommandRequest;
import io.github.herrcht.apps.iam.shell.AdminCommandModels.AdminCommandResult;
import io.github.herrcht.apps.shared.config.ServerProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/internal/admin")
@RequiredArgsConstructor
public class InternalAdminController {

    private final ServerProperties serverProperties;
    private final Environment environment;
    private final AdminCommandExecutor commandExecutor;

    public record AdminPingResponse(
            String status,
            String serverName,
            List<String> activeProfiles,
            Instant serverTime
    ) {}

    @GetMapping("/ping")
    public ResponseEntity<AdminPingResponse> ping() {
        return ResponseEntity.ok(new AdminPingResponse(
                "ONLINE",
                serverProperties.getName(),
                List.of(environment.getActiveProfiles()),
                Instant.now()
        ));
    }

    @PostMapping("/execute")
    public ResponseEntity<AdminCommandResult> execute(@RequestBody AdminCommandRequest request) {
        AdminCommandResult result = commandExecutor.execute(request);
        if (!result.success()) {
            return ResponseEntity.badRequest().body(result);
        }
        return ResponseEntity.ok(result);
    }
}