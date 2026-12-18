package io.github.herrcht.apps.iam;

import io.github.herrcht.apps.iam.shell.AdminApiKeyFilter;
import io.github.herrcht.apps.iam.shell.AdminCommandExecutor;
import io.github.herrcht.apps.iam.shell.AdminCommandModels.AdminCommandRequest;
import io.github.herrcht.apps.iam.shell.AdminCommandModels.AdminCommandResult;
import io.github.herrcht.apps.iam.shell.AdminTokenManager;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HerrchtShellRunner {

    private static final String DEFAULT_HOST = "http://127.0.0.1:9090";
    private static final Path DEFAULT_TOKEN_PATH = Path.of(".data", "admin.token");
    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private HerrchtShellRunner() {
    }

    public record ShellOptions(
            String host,
            boolean explicitHost,
            String token,
            List<String> commandArgs
    ) {}

    public static int run(Class<?> applicationClass, String[] args) {
        ShellOptions options;
        try {
            options = parseArgs(args);
        } catch (IllegalArgumentException ex) {
            System.err.println("Argument error: " + ex.getMessage());
            printUsage();
            return 1;
        }

        if (options.commandArgs().isEmpty() || "help".equals(options.commandArgs().getFirst())) {
            printUsage();
            return 0;
        }

        boolean serverReachable = isServerReachable(options.host());

        if (serverReachable) {
            if (options.token() == null || options.token().isBlank()) {
                System.err.println("Error: Server is ONLINE at " + options.host()
                        + ", but no API key was provided via -t, HERRCHT_ADMIN_TOKEN, or " + DEFAULT_TOKEN_PATH);
                return 2;
            }
            return executeOnline(options);
        }

        if (options.explicitHost() && !isLoopbackHost(options.host())) {
            System.err.println("Error: Remote server at " + options.host() + " is unreachable.");
            return 2;
        }

        return executeOffline(applicationClass, options);
    }

    public static ShellOptions parseArgs(String[] args) {
        String host = System.getenv().getOrDefault("HERRCHT_ADMIN_HOST", DEFAULT_HOST);
        boolean explicitHost = System.getenv("HERRCHT_ADMIN_HOST") != null;
        String token = System.getenv("HERRCHT_ADMIN_TOKEN");
        List<String> remaining = new ArrayList<>();

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("-h".equals(arg) || "--host".equals(arg)) {
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("Missing value for " + arg);
                }
                host = normalizeHost(args[++i]);
                explicitHost = true;
            } else if ("-t".equals(arg) || "--token".equals(arg)) {
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("Missing value for " + arg);
                }
                token = args[++i].trim();
            } else {
                remaining.add(arg);
            }
        }

        if (token == null || token.isBlank()) {
            token = AdminTokenManager.readTokenFromDisk(DEFAULT_TOKEN_PATH).orElse(null);
        }

        return new ShellOptions(host, explicitHost, token, List.copyOf(remaining));
    }

    public static AdminCommandRequest parseCommandRequest(List<String> commandArgs) {
        if (commandArgs.size() < 2) {
            throw new IllegalArgumentException("Incomplete command. Specify <resource> <action> [args...] [--options]");
        }
        String resource = commandArgs.get(0);
        String action = commandArgs.get(1);
        List<String> positional = new ArrayList<>();
        Map<String, String> options = new LinkedHashMap<>();

        for (int i = 2; i < commandArgs.size(); i++) {
            String token = commandArgs.get(i);
            if (token.startsWith("--")) {
                String stripped = token.substring(2);
                int eqIdx = stripped.indexOf('=');
                if (eqIdx > 0) {
                    options.put(stripped.substring(0, eqIdx), stripped.substring(eqIdx + 1));
                } else {
                    if (i + 1 >= commandArgs.size()) {
                        throw new IllegalArgumentException("Missing value for option " + token);
                    }
                    options.put(stripped, commandArgs.get(++i));
                }
            } else {
                positional.add(token);
            }
        }

        return new AdminCommandRequest(resource, action, List.copyOf(positional), Map.copyOf(options));
    }

    private static int executeOnline(ShellOptions options) {
        String firstToken = options.commandArgs().getFirst();
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();

            if ("status".equals(firstToken)) {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(options.host() + "/internal/admin/ping"))
                        .header(AdminApiKeyFilter.ADMIN_KEY_HEADER, options.token())
                        .timeout(Duration.ofSeconds(5))
                        .GET()
                        .build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 401) {
                    System.err.println("Authentication failed (401): Invalid X-Admin-Key for " + options.host());
                    return 2;
                }
                if (response.statusCode() != 200) {
                    System.err.println("Management API error (" + response.statusCode() + "): " + response.body());
                    return 1;
                }
                System.out.println("[ONLINE] Connected to " + options.host());
                System.out.println(response.body());
                return 0;
            }

            AdminCommandRequest commandRequest = parseCommandRequest(options.commandArgs());
            String payload = JSON.writeValueAsString(commandRequest);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(options.host() + "/internal/admin/execute"))
                    .header(AdminApiKeyFilter.ADMIN_KEY_HEADER, options.token())
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(10))
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 401) {
                System.err.println("Authentication failed (401): Invalid X-Admin-Key for " + options.host());
                return 2;
            }

            AdminCommandResult result = JSON.readValue(response.body(), AdminCommandResult.class);
            printResult("[ONLINE]", result);
            return result.success() ? 0 : 1;
        } catch (IllegalArgumentException ex) {
            System.err.println("Argument error: " + ex.getMessage());
            printUsage();
            return 1;
        } catch (Exception ex) {
            System.err.println("Failed to communicate with Management API: " + ex.getMessage());
            return 2;
        }
    }

    private static int executeOffline(Class<?> applicationClass, ShellOptions options) {
        String firstToken = options.commandArgs().getFirst();
        if ("status".equals(firstToken)) {
            System.out.println("[OFFLINE] No running server detected at " + options.host() + ". Booting direct database context...");
            try (ConfigurableApplicationContext ctx = bootOfflineContext(applicationClass)) {
                System.out.println("[OFFLINE] Database connection verified. Ready for direct administrative commands.");
                return 0;
            } catch (Exception ex) {
                System.err.println("Offline context initialization failed: " + ex.getMessage());
                return 1;
            }
        }

        AdminCommandRequest commandRequest;
        try {
            commandRequest = parseCommandRequest(options.commandArgs());
        } catch (IllegalArgumentException ex) {
            System.err.println("Argument error: " + ex.getMessage());
            printUsage();
            return 1;
        }

        try (ConfigurableApplicationContext ctx = bootOfflineContext(applicationClass)) {
            AdminCommandExecutor executor = ctx.getBean(AdminCommandExecutor.class);
            AdminCommandResult result = executor.execute(commandRequest);
            printResult("[OFFLINE]", result);
            return result.success() ? 0 : 1;
        } catch (Exception ex) {
            System.err.println("Offline execution failed: " + ex.getMessage());
            return 1;
        }
    }

    private static ConfigurableApplicationContext bootOfflineContext(Class<?> applicationClass) {
        return new SpringApplicationBuilder(applicationClass)
                .web(WebApplicationType.NONE)
                .properties(
                        "herrcht.server.admin-shell.enabled=false",
                        "spring.task.scheduling.enabled=false",
                        "spring.main.banner-mode=off"
                )
                .run();
    }

    private static void printResult(String modeTag, AdminCommandResult result) {
        if (result.success()) {
            System.out.println(modeTag + " " + result.message());
            if (result.data() != null) {
                System.out.println(JSON.writerWithDefaultPrettyPrinter().writeValueAsString(result.data()));
            }
        } else {
            System.err.println(modeTag + " Error: " + result.message());
        }
    }

    static boolean isServerReachable(String host) {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofMillis(750))
                    .build();
            HttpRequest probe = HttpRequest.newBuilder()
                    .uri(URI.create(host + "/internal/admin/ping"))
                    .timeout(Duration.ofMillis(750))
                    .GET()
                    .build();
            HttpResponse<Void> response = client.send(probe, HttpResponse.BodyHandlers.discarding());
            return response.statusCode() > 0;
        } catch (Exception ex) {
            return false;
        }
    }

    static boolean isLoopbackHost(String hostUrl) {
        try {
            String host = URI.create(hostUrl).getHost();
            return "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host) || "::1".equals(host);
        } catch (Exception ex) {
            return false;
        }
    }

    private static String normalizeHost(String raw) {
        String trimmed = raw.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            trimmed = "http://" + trimmed;
        }
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private static void printUsage() {
        System.out.println("""
                Usage: herrcht-server shell [-h <host:port>] [-t <api-key>] <command> [args...]

                Options:
                  -h, --host <url>     Management API address (default: http://127.0.0.1:9090)
                  -t, --token <key>    Admin API key (default: HERRCHT_ADMIN_TOKEN or .data/admin.token)

                Commands:
                  status                                              Check ONLINE (Management API) or OFFLINE (direct DB)
                  user list [--query <text>] [--page <n>] [--size <n>]
                  user get <nickname|userId>
                  user create --nickname <nick> --password <pass> [--email <email>] [--role <code|id>]
                  user role <nickname|userId> <PLAYER|MODERATOR|ADMIN|CUSTOM|NONE>
                  user rename <nickname|userId> <newNickname>
                  user reset-password <nickname|userId> <newPassword>
                  user delete <nickname|userId>
                  role list
                  role get <roleCode|roleId>
                  role permissions
                  role create --code <CODE> --name <Name> [--description <desc>] [--priority <n>] [--permissions <P1,P2>]
                  role update <roleCode|roleId> [--name <Name>] [--description <desc>] [--priority <n>] [--permissions <P1,P2>]
                  role delete <roleCode|roleId>
                  session list <nickname|userId>
                  session revoke <nickname|userId> [--session <sessionId>]
                """);
    }
}