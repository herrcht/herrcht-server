package io.github.herrcht.apps.iam.shell;

import io.github.herrcht.apps.iam.HerrchtShellRunner;
import io.github.herrcht.apps.iam.repository.RoleRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.shared.config.ServerProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminShellCommandsIntegrationTest {

    @TempDir
    static Path tempDir;

    static Path tokenFilePath;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        tokenFilePath = tempDir.resolve("admin.token");
        registry.add("herrcht.server.admin-shell.enabled", () -> "true");
        registry.add("herrcht.server.admin-shell.port", () -> "19091");
        registry.add("herrcht.server.admin-shell.token-file", () -> tokenFilePath.toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private ServerProperties serverProperties;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanupDatabase();
        serverProperties.getAdmin().setUserRenameEnabled(true);
        serverProperties.getAdmin().setUserPasswordResetEnabled(true);
        serverProperties.getAdmin().setUserDeleteEnabled(false);
    }

    @AfterEach
    void tearDown() {
        cleanupDatabase();
        serverProperties.getAdmin().setUserRenameEnabled(true);
        serverProperties.getAdmin().setUserPasswordResetEnabled(false);
        serverProperties.getAdmin().setUserDeleteEnabled(false);
    }

    private void cleanupDatabase() {
        jdbcTemplate.update("DELETE FROM SPRING_SESSION");
        userRepository.deleteAll();
        roleRepository.findAll().stream()
                .filter(role -> !role.isSystem())
                .forEach(roleRepository::delete);
    }

    @Test
    void shouldExecuteFullUserRoleAndSessionCrudViaOnlineManagementEndpoint() throws Exception {
        String validToken = Files.readString(tokenFilePath).trim();
        int adminPort = serverProperties.getAdminShell().getPort();

        // 1. Cria usuário comum via Shell command
        mockMvc.perform(post("/internal/admin/execute")
                        .with(req -> {
                            req.setLocalPort(adminPort);
                            return req;
                        })
                        .header(AdminApiKeyFilter.ADMIN_KEY_HEADER, validToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resource": "user",
                                  "action": "create",
                                  "args": [],
                                  "options": {
                                    "nickname": "OperatorOne",
                                    "email": "op@herrcht.io",
                                    "password": "StrongOperatorPass123!"
                                  }
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.role").value("PLAYER"));

        // 2. Faz login na porta pública para gerar uma sessão ativa
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setLocalPort(8080);
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nickname": "OperatorOne",
                                  "password": "StrongOperatorPass123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String sessionToken = loginResult.getResponse().getHeader("X-Auth-Token");

        // 3. Lista sessões do usuário via Shell
        mockMvc.perform(post("/internal/admin/execute")
                        .with(req -> {
                            req.setLocalPort(adminPort);
                            return req;
                        })
                        .header(AdminApiKeyFilter.ADMIN_KEY_HEADER, validToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resource": "session",
                                  "action": "list",
                                  "args": ["OperatorOne"],
                                  "options": {}
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)));

        // 4. Promove usuário a ADMIN via Shell -> revoga sessão ativa imediatamente
        mockMvc.perform(post("/internal/admin/execute")
                        .with(req -> {
                            req.setLocalPort(adminPort);
                            return req;
                        })
                        .header(AdminApiKeyFilter.ADMIN_KEY_HEADER, validToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resource": "user",
                                  "action": "role",
                                  "args": ["OperatorOne", "ADMIN"],
                                  "options": {}
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"));

        // Sessão antiga foi invalidada (401)
        mockMvc.perform(get("/api/auth/me")
                        .with(req -> {
                            req.setLocalPort(8080);
                            return req;
                        })
                        .header("X-Auth-Token", sessionToken))
                .andExpect(status().isUnauthorized());

        // 5. Respeita flag userDeleteEnabled=false -> retorna 400 com FEATURE_DISABLED
        mockMvc.perform(post("/internal/admin/execute")
                        .with(req -> {
                            req.setLocalPort(adminPort);
                            return req;
                        })
                        .header(AdminApiKeyFilter.ADMIN_KEY_HEADER, validToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resource": "user",
                                  "action": "delete",
                                  "args": ["OperatorOne"],
                                  "options": {}
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // 6. Mesmo habilitando userDeleteEnabled=true, usuário com ADMIN não pode ser excluído
        serverProperties.getAdmin().setUserDeleteEnabled(true);
        mockMvc.perform(post("/internal/admin/execute")
                        .with(req -> {
                            req.setLocalPort(adminPort);
                            return req;
                        })
                        .header(AdminApiKeyFilter.ADMIN_KEY_HEADER, validToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resource": "user",
                                  "action": "delete",
                                  "args": ["OperatorOne"],
                                  "options": {}
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void shouldParseCliCommandArgumentsAndOptions() {
        var req = HerrchtShellRunner.parseCommandRequest(List.of(
                "role", "create",
                "--code", "HELPER",
                "--name=Community Helper",
                "--priority", "15",
                "--permissions", "USER_VIEW_DETAILS,USER_VIEW_SESSIONS"
        ));

        assertThat(req.resource()).isEqualTo("role");
        assertThat(req.action()).isEqualTo("create");
        assertThat(req.args()).isEmpty();
        assertThat(req.options())
                .containsEntry("code", "HELPER")
                .containsEntry("name", "Community Helper")
                .containsEntry("priority", "15")
                .containsEntry("permissions", "USER_VIEW_DETAILS,USER_VIEW_SESSIONS");
    }
}