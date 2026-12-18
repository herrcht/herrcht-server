package io.github.herrcht.apps.iam.shell;

import io.github.herrcht.apps.iam.HerrchtShellRunner;
import io.github.herrcht.apps.shared.config.ServerProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminShellInfrastructureTest {

    @TempDir
    static Path tempDir;

    static Path tokenFilePath;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ServerProperties serverProperties;

    @DynamicPropertySource
    static void configureAdminShellProperties(DynamicPropertyRegistry registry) {
        tokenFilePath = tempDir.resolve("admin.token");
        registry.add("herrcht.server.admin-shell.enabled", () -> "true");
        registry.add("herrcht.server.admin-shell.port", () -> "19090");
        registry.add("herrcht.server.admin-shell.token-file", () -> tokenFilePath.toString());
    }

    @Test
    void shouldGenerateAndPersistAdminTokenInDisk() throws Exception {
        assertThat(Files.exists(tokenFilePath)).isTrue();
        String diskToken = Files.readString(tokenFilePath).trim();
        assertThat(diskToken).startsWith("hcht_adm_");

        // Segunda chamada deve reutilizar exatamente o mesmo token persistido
        String reloadedToken = AdminTokenManager.loadOrGenerateToken(tokenFilePath);
        assertThat(reloadedToken).isEqualTo(diskToken);
    }

    @Test
    void shouldIsolateAdminEndpointsToAdminPortAndRequireValidApiKey() throws Exception {
        String validToken = Files.readString(tokenFilePath).trim();
        int adminPort = serverProperties.getAdminShell().getPort();

        // 1. Porta pública (8080) oculta completamente /internal/admin/** mesmo com token válido
        mockMvc.perform(get("/internal/admin/ping")
                        .with(req -> {
                            req.setLocalPort(8080);
                            return req;
                        })
                        .header(AdminApiKeyFilter.ADMIN_KEY_HEADER, validToken))
                .andExpect(status().isNotFound());

        // 2. Porta administrativa (19090) oculta rotas públicas do jogo
        mockMvc.perform(get("/api/ping")
                        .with(req -> {
                            req.setLocalPort(adminPort);
                            return req;
                        })
                        .header(AdminApiKeyFilter.ADMIN_KEY_HEADER, validToken))
                .andExpect(status().isNotFound());

        // 3. Porta administrativa sem X-Admin-Key -> 401 INVALID_ADMIN_KEY
        mockMvc.perform(get("/internal/admin/ping")
                        .with(req -> {
                            req.setLocalPort(adminPort);
                            return req;
                        }))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_ADMIN_KEY"));

        // 4. Porta administrativa com X-Admin-Key válida -> 200 ONLINE
        mockMvc.perform(get("/internal/admin/ping")
                        .with(req -> {
                            req.setLocalPort(adminPort);
                            return req;
                        })
                        .header(AdminApiKeyFilter.ADMIN_KEY_HEADER, validToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ONLINE"))
                .andExpect(jsonPath("$.serverName").value(serverProperties.getName()));
    }

    @Test
    void shouldParseShellFlagsAndFailFastWhenRemoteHostIsUnreachable() {
        var parsed = HerrchtShellRunner.parseArgs(new String[]{
                "-h", "10.255.255.1:9090",
                "-t", "hcht_adm_custom",
                "status"
        });

        assertThat(parsed.host()).isEqualTo("http://10.255.255.1:9090");
        assertThat(parsed.explicitHost()).isTrue();
        assertThat(parsed.token()).isEqualTo("hcht_adm_custom");
        assertThat(parsed.commandArgs()).containsExactly("status");

        int exitCode = HerrchtShellRunner.run(Object.class, new String[]{
                "-h", "127.0.0.1:59999",
                "--host", "192.0.2.1:9090",
                "status"
        });
        assertThat(exitCode).isEqualTo(2);
    }
}