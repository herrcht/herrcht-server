package io.github.herrcht.apps.shared.startup;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StartupLockIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ServerReadinessService readinessService;

    @AfterEach
    void cleanup() {
        readinessService.markReady();
    }

    @Test
    @DisplayName("Should return online=false on /api/status and 503 on other /api routes while starting")
    void shouldBlockApiDuringStartupAndRestoreWhenReady() throws Exception {
        readinessService.markStarting();
        try {
            mockMvc.perform(get("/api/version"))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/ping"))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/status"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.online").value(false));

            mockMvc.perform(get("/api/v1/planets/capital"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(jsonPath("$.code").value("SERVER_STARTING"));
        } finally {
            readinessService.markReady();
        }

        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.online").value(true));
    }
}