package io.github.herrcht.iam.web;

import io.github.herrcht.iam.Permission;
import io.github.herrcht.iam.domain.Role;
import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.repository.RoleRepository;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.iam.web.dto.ChangeLanguageRequest;
import io.github.herrcht.iam.web.dto.LoginRequest;
import io.github.herrcht.iam.web.dto.RegisterRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import tools.jackson.databind.ObjectMapper;

import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserPreferredLanguageIntegrationTest {

    private static final String STRONG_PASSWORD = "StrongPassword123";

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
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanup() {
        jdbcTemplate.update("DELETE FROM SPRING_SESSION");
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Should normalize valid preferredLanguage on register and reject invalid language tags")
    void registerNormalizesValidPreferredLanguageAndRejectsInvalidTag() throws Exception {
        // 1. Registro com tag BCP-47 válida em caixa mista ("pt-br") -> normaliza para "pt-BR"
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("NavigatorOne", "nav1@herrcht.io", STRONG_PASSWORD, "pt-br")
                        )))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nickname", is("NavigatorOne")))
                .andExpect(jsonPath("$.preferredLanguage", is("pt-BR")));

        // 2. Registro sem preferredLanguage -> permanece null
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("NavigatorTwo", "nav2@herrcht.io", STRONG_PASSWORD, null)
                        )))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.preferredLanguage", nullValue()));

        // 3. Registro com tag inválida ("pt_BR") -> 400 Bad Request
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("NavigatorThree", "nav3@herrcht.io", STRONG_PASSWORD, "pt_BR")
                        )))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should allow authenticated user to update and clear own preferredLanguage")
    void authenticatedUserCanUpdateAndClearOwnPreferredLanguage() throws Exception {
        createUser("CaptainVega", "vega@herrcht.io", null, null);
        String sessionToken = loginAndGetToken("CaptainVega");

        // Atualiza para es-419
        mockMvc.perform(patch("/api/auth/me/language")
                        .header("X-Auth-Token", sessionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangeLanguageRequest("es-419"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage", is("es-419")));

        // Confirma persistência no GET /api/auth/me
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", sessionToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage", is("es-419")));

        // Limpa preferência enviando null
        mockMvc.perform(patch("/api/auth/me/language")
                        .header("X-Auth-Token", sessionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangeLanguageRequest(null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage", nullValue()));

        // Rejeita código inválido com 400 Bad Request
        mockMvc.perform(patch("/api/auth/me/language")
                        .header("X-Auth-Token", sessionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangeLanguageRequest("123-invalid"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should require USER_EDIT_LANGUAGE authority to change another user's language")
    void adminEndpointRequiresUserEditLanguageAuthority() throws Exception {
        User target = createUser("TargetPlayer", "target@herrcht.io", null, "en");
        createUser("RegularPlayer", "regular@herrcht.io", null, "en");

        String roleCode = "LANG_EDITOR_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Role languageEditorRole = roleRepository.save(Role.builder()
                .code(roleCode)
                .name("Language Editor")
                .description("Can edit user preferred language")
                .system(false)
                .permissions(Set.of(Permission.USER_EDIT_LANGUAGE))
                .build());

        createUser("LangAdmin", "langadmin@herrcht.io", languageEditorRole, "en");

        // 1. Jogador comum sem USER_EDIT_LANGUAGE recebe 403 Forbidden
        String regularToken = loginAndGetToken("RegularPlayer");
        mockMvc.perform(patch("/api/iam/users/{userId}/language", target.getId())
                        .header("X-Auth-Token", regularToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangeLanguageRequest("fr-CA"))))
                .andExpect(status().isForbidden());

        // 2. Usuário com USER_EDIT_LANGUAGE consegue alterar o idioma de outro usuário
        String editorToken = loginAndGetToken("LangAdmin");
        mockMvc.perform(patch("/api/iam/users/{userId}/language", target.getId())
                        .header("X-Auth-Token", editorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangeLanguageRequest("fr-ca"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(target.getId().toString())))
                .andExpect(jsonPath("$.preferredLanguage", is("fr-CA")));
    }

    private User createUser(String nickname, String email, Role role, String preferredLanguage) {
        return userRepository.save(User.builder()
                .nickname(nickname)
                .email(email)
                .emailVerified(false)
                .preferredLanguage(preferredLanguage)
                .passwordHash(passwordEncoder.encode(STRONG_PASSWORD))
                .role(role)
                .build());
    }

    private String loginAndGetToken(String nickname) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(nickname, STRONG_PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();

        String sessionToken = result.getResponse().getHeader("X-Auth-Token");
        assertNotNull(sessionToken);
        assertFalse(sessionToken.isBlank());
        return sessionToken;
    }
}