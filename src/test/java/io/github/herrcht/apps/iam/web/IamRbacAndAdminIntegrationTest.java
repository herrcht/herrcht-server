package io.github.herrcht.apps.iam.web;

import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.repository.RoleRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.shared.config.ServerProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IamRbacAndAdminIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ServerProperties serverProperties;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User adminUser;
    private User playerUser;
    private String adminToken;
    private String playerToken;

    @BeforeEach
    void setUp() throws Exception {
        cleanupDatabase();

        serverProperties.getAdmin().setUserRenameEnabled(true);
        serverProperties.getAdmin().setUserPasswordResetEnabled(true);
        serverProperties.getAdmin().setUserDeleteEnabled(false);

        Role adminRole = roleRepository.findByCode("ADMIN").orElseThrow();

        adminUser = userRepository.save(User.builder()
                .nickname("SupremeAdmin")
                .email("admin@herrcht.io")
                .passwordHash(passwordEncoder.encode("StrongAdminPass123!"))
                .role(adminRole)
                .build());

        playerUser = userRepository.save(User.builder()
                .nickname("RegularPilot")
                .email("pilot@herrcht.io")
                .passwordHash(passwordEncoder.encode("StrongPilotPass123!"))
                .build());

        adminToken = loginAndGetToken("SupremeAdmin", "StrongAdminPass123!");
        playerToken = loginAndGetToken("RegularPilot", "StrongPilotPass123!");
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

    private String loginAndGetToken(String nickname, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nickname": "%s",
                                  "password": "%s"
                                }
                                """.formatted(nickname, password)))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getHeader("X-Auth-Token");
    }

    @Test
    void playerShouldReceive403ForbiddenOnIamAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/iam/roles")
                        .header("X-Auth-Token", playerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(get("/api/iam/users")
                        .header("X-Auth-Token", playerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void adminShouldManageCustomRolesAndBeBlockedFromModifyingSystemRoles() throws Exception {
        // 1. Cria role customizada
        MvcResult createResult = mockMvc.perform(post("/api/iam/roles")
                        .header("X-Auth-Token", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "support_agent",
                                  "name": "Support Agent",
                                  "description": "Can view user details and sessions",
                                  "priority": 20,
                                  "permissions": ["USER_VIEW_DETAILS", "USER_VIEW_SESSIONS", "ROLE_ADMIN"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("SUPPORT_AGENT"))
                .andExpect(jsonPath("$.system").value(false))
                .andExpect(jsonPath("$.permissions", containsInAnyOrder("USER_VIEW_DETAILS", "USER_VIEW_SESSIONS")))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String customRoleId = createdJson.get("id").asText();

        // 2. Atualiza role customizada
        mockMvc.perform(put("/api/iam/roles/{roleId}", customRoleId)
                        .header("X-Auth-Token", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Senior Support",
                                  "description": "Updated description",
                                  "priority": 30,
                                  "permissions": ["USER_VIEW_DETAILS"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Senior Support"))
                .andExpect(jsonPath("$.permissions", contains("USER_VIEW_DETAILS")));

        // 3. Exclui role customizada
        mockMvc.perform(delete("/api/iam/roles/{roleId}", customRoleId)
                        .header("X-Auth-Token", adminToken))
                .andExpect(status().isNoContent());

        // 4. Tenta excluir role de sistema (ADMIN) -> 403 SYSTEM_ROLE_MODIFICATION_FORBIDDEN
        Role systemAdmin = roleRepository.findByCode("ADMIN").orElseThrow();
        mockMvc.perform(delete("/api/iam/roles/{roleId}", systemAdmin.getId())
                        .header("X-Auth-Token", adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SYSTEM_ROLE_MODIFICATION_FORBIDDEN"));
    }

    @Test
    void adminShouldSearchUsersAssignRoleAndInvalidateTargetSessions() throws Exception {
        // Busca por trecho de nickname
        mockMvc.perform(get("/api/iam/users")
                        .param("query", "regular")
                        .header("X-Auth-Token", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].nickname").value("RegularPilot"));

        // Atribui MODERATOR ao jogador -> sessão anterior do jogador deve ser invalidada
        Role moderatorRole = roleRepository.findByCode("MODERATOR").orElseThrow();

        mockMvc.perform(put("/api/iam/users/{userId}/role", playerUser.getId())
                        .header("X-Auth-Token", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "roleId": "%s"
                                }
                                """.formatted(moderatorRole.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MODERATOR"));

        // Token antigo do jogador agora retorna 401
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", playerToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminActionsShouldRespectFeatureFlagsAndProtectAdminAccountsFromDeletion() throws Exception {
        // Flag de exclusão vem false por padrão -> 403 FEATURE_DISABLED
        mockMvc.perform(delete("/api/iam/users/{userId}", playerUser.getId())
                        .header("X-Auth-Token", adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FEATURE_DISABLED"));

        // Habilita exclusão: conta ADMIN continua protegida -> 403 ADMIN_USER_DELETION_FORBIDDEN
        serverProperties.getAdmin().setUserDeleteEnabled(true);

        mockMvc.perform(delete("/api/iam/users/{userId}", adminUser.getId())
                        .header("X-Auth-Token", adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ADMIN_USER_DELETION_FORBIDDEN"));

        // Conta comum é excluída com sucesso
        mockMvc.perform(delete("/api/iam/users/{userId}", playerUser.getId())
                        .header("X-Auth-Token", adminToken))
                .andExpect(status().isNoContent());

        assertThat(userRepository.findById(playerUser.getId())).isEmpty();
    }

    @Test
    void userShouldListAndRevokeOwnOtherSessions() throws Exception {
        String secondDeviceToken = loginAndGetToken("RegularPilot", "StrongPilotPass123!");

        mockMvc.perform(get("/api/auth/sessions")
                        .header("X-Auth-Token", secondDeviceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Revoga todas as outras sessões mantendo a atual
        mockMvc.perform(delete("/api/auth/sessions")
                        .header("X-Auth-Token", secondDeviceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revokedCount").value(1));

        // Primeira sessão foi encerrada (401), sessão atual segue ativa (200)
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", playerToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", secondDeviceToken))
                .andExpect(status().isOk());
    }
}