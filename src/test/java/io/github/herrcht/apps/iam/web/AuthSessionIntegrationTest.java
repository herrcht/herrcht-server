package io.github.herrcht.apps.iam.web;

import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.iam.web.dto.ChangeNickname;
import io.github.herrcht.apps.iam.web.dto.LoginRequest;
import io.github.herrcht.apps.iam.web.dto.RegisterRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthSessionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanup() {
        jdbcTemplate.update("DELETE FROM SPRING_SESSION");
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Should execute full auth session lifecycle and return RFC 9457 problem details on errors")
    void shouldExecuteFullSessionLifecycle() throws Exception {
        var registerPayload = new RegisterRequest("Imperador", "imp@herrcht.io", "senhaForte123", null);

        // 1. Register
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nickname").value("Imperador"))
                .andExpect(jsonPath("$.email").value("imp@herrcht.io"));

        // Marca o e-mail como verificado (vínculo forte) para validar a proteção contra duplicidade
        var imperador = userRepository.findByNicknameIgnoreCase("Imperador").orElseThrow();
        imperador.setEmailVerified(true);
        userRepository.saveAndFlush(imperador);

        // 2. Duplicate verified email returns RFC 9457 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest("OutroNick", "imp@herrcht.io", "senhaForte123", null))))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_IN_USE"))
                .andExpect(jsonPath("$.detail").value("The provided email address is already in use."));

        // 3. Unauthenticated access returns RFC 9457 401
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        // 4. Invalid login returns RFC 9457 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("Imperador", "wrongPass"))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        // 5. Valid login emits X-Auth-Token
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("Imperador", "senhaForte123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("Imperador"))
                .andReturn();

        String sessionToken = loginResult.getResponse().getHeader("X-Auth-Token");
        assertNotNull(sessionToken);
        assertFalse(sessionToken.isBlank());

        // 6. Access /me with X-Auth-Token
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", sessionToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.nickname").value("Imperador"))
                .andExpect(jsonPath("$.email").value("imp@herrcht.io"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        // Change nickname -> updates profile and rejects duplicate/invalid nicknames
        mockMvc.perform(patch("/api/auth/me/nickname")
                        .header("X-Auth-Token", sessionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangeNickname("Imperador II"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("Imperador II"));

        mockMvc.perform(patch("/api/auth/me/nickname")
                        .header("X-Auth-Token", sessionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangeNickname("x"))))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));

        // 7. Logout revokes session
        mockMvc.perform(post("/api/auth/logout")
                        .header("X-Auth-Token", sessionToken))
                .andExpect(status().isNoContent());

        // 8. Reusing revoked token returns 401
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", sessionToken))
                .andExpect(status().isUnauthorized());
    }
}