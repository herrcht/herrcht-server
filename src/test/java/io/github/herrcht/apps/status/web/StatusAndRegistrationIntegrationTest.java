package io.github.herrcht.apps.status.web;

import io.github.herrcht.apps.iam.web.dto.RegisterRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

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

    @TempDir
    static Path tempDocsDir;

    @DynamicPropertySource
    static void registerDocsDir(DynamicPropertyRegistry registry) {
        registry.add("herrcht.server.docs-dir", () -> tempDocsDir.toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @AfterEach
    void cleanup() throws IOException {
        Files.deleteIfExists(tempDocsDir.resolve("motd.en.md"));
        Files.deleteIfExists(tempDocsDir.resolve("motd.pt.md"));
        Files.deleteIfExists(tempDocsDir.resolve("rules.en.md"));
    }

    @Test
    @DisplayName("Should return server status with validated links and default English markdown docs")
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
    @DisplayName("Should return localized docs when available and fallback to 'en' when missing or invalid")
    void shouldReturnLocalizedStatusDocsWithFallback() throws Exception {
        Files.writeString(tempDocsDir.resolve("motd.en.md"), "English MOTD");
        Files.writeString(tempDocsDir.resolve("motd.pt.md"), "MOTD em Português");
        Files.writeString(tempDocsDir.resolve("rules.en.md"), "English Rules");

        // Requested 'pt': returns motd.pt.md and falls back to rules.en.md
        mockMvc.perform(get("/api/status").param("language", "pt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.docs.motd").value("MOTD em Português"))
                .andExpect(jsonPath("$.docs.rules").value("English Rules"));

        // Requested invalid code: falls back to 'en'
        mockMvc.perform(get("/api/status").param("language", "invalid-lang"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.docs.motd").value("English MOTD"))
                .andExpect(jsonPath("$.docs.rules").value("English Rules"));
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
        var req = new RegisterRequest("BlockedUser", "blocked@herrcht.org", "secret1234567", null);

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