package io.github.herrcht.identity.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthSessionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Deve completar fluxo de registro, login com X-Auth-Token, acesso a /me e logout com revogação")
    void shouldExecuteFullSessionLifecycle() throws Exception {
        var registerPayload = new AuthController.RegisterRequest("imperador", "senhaForte123", "imp@herrcht.io");

        // 1. Registro
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("imperador"));

        // 2. Acesso sem token deve retornar 401
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());

        // 3. Login e captura do header X-Auth-Token
        var loginPayload = new AuthController.LoginRequest("imperador", "senhaForte123");
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginPayload)))
                .andExpect(status().isOk())
                .andReturn();

        String sessionToken = loginResult.getResponse().getHeader("X-Auth-Token");
        assertNotNull(sessionToken, "O header X-Auth-Token deve ser retornado no login");
        assertFalse(sessionToken.isBlank());

        // 4. Acesso autenticado usando X-Auth-Token
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("X-Auth-Token", sessionToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("imperador"));

        // 5. Logout invalidando a sessão no banco
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("X-Auth-Token", sessionToken))
                .andExpect(status().isNoContent());

        // 6. Tentativa de reuso do token revogado deve retornar 401
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("X-Auth-Token", sessionToken))
                .andExpect(status().isUnauthorized());
    }
}