package io.github.herrcht.status.web;

import io.github.herrcht.identity.web.dto.RegisterRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "herrcht.server.name=Test Realm",
        "herrcht.server.registration-enabled=false",
        "herrcht.server.links.homepage-url=https://herrcht.example.org",
        "herrcht.server.links.terms-of-service-url=invalid-link",
        "herrcht.server.rate-limit.store=jdbc",
        "herrcht.server.rate-limit.trusted-proxies="
})
class StatusAndRegistrationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Should return server status with validated links and markdown docs")
    void shouldReturnServerStatus() throws Exception {
        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serverName").value("Test Realm"))
                .andExpect(jsonPath("$.online").value(true))
                .andExpect(jsonPath("$.registrationEnabled").value(false))
                .andExpect(jsonPath("$.links.homepageUrl").value("https://herrcht.example.org"))
                .andExpect(jsonPath("$.links.termsOfServiceUrl").isEmpty())
                .andExpect(jsonPath("$.docs.welcome").isNotEmpty())
                .andExpect(jsonPath("$.docs.motd").isNotEmpty())
                .andExpect(jsonPath("$.docs.rules").isNotEmpty());
    }

    @Test
    @DisplayName("Should echo clientTimestamp and return serverReceivedAt on /ping")
    void shouldRespondToPing() throws Exception {
        mockMvc.perform(get("/api/ping").param("clientTimestamp", "1733500000000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientTimestamp").value(1733500000000L))
                .andExpect(jsonPath("$.serverReceivedAt").isNotEmpty());
    }

    @Test
    @DisplayName("Should return 403 REGISTRATION_DISABLED when registration is disabled")
    void shouldBlockRegistrationWhenDisabled() throws Exception {
        var req = new RegisterRequest("BlockedUser", "blocked@herrcht.org", "secret123");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("REGISTRATION_DISABLED"));
    }

    @Test
    @DisplayName("Should return server version on /api/version")
    void shouldReturnServerVersion() throws Exception {
        mockMvc.perform(get("/api/version"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("dev"));
    }
}