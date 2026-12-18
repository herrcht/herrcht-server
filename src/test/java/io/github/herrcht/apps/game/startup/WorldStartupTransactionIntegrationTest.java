package io.github.herrcht.apps.game.startup;

import io.github.herrcht.apps.game.domain.Civilization;
import io.github.herrcht.apps.game.domain.Planet;
import io.github.herrcht.apps.game.repository.CivilizationRepository;
import io.github.herrcht.apps.game.repository.PlanetRepository;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.shared.startup.ServerReadinessService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WorldStartupTransactionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WorldStartupRunner worldStartupRunner;

    @Autowired
    private ServerReadinessService readinessService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CivilizationRepository civilizationRepository;

    @MockitoSpyBean
    private PlanetRepository planetRepository;

    @AfterEach
    void cleanup() {
        reset(planetRepository);
        planetRepository.deleteAll();
        civilizationRepository.deleteAll();
        userRepository.deleteAll();
        readinessService.markReady();
    }

    @Test
    @DisplayName("Should keep API locked (503) when startup transaction rolls back, and unlock after successful commit")
    void shouldEnforceTransactionCommitBeforeReadiness() throws Exception {
        Instant now = Instant.now();
        User user = userRepository.save(User.builder()
                .nickname("StartupTestUser")
                .email("startup-test@herrcht.io")
                .passwordHash("hashed")
                .build());
        UUID userId = user.getId();

        civilizationRepository.save(new Civilization(userId, new BigDecimal("500"), now));
        planetRepository.save(new Planet(UUID.randomUUID(), userId, "Vanguard I", new BigDecimal("100"), now));

        // 1. Force persistence failure during startup sync -> triggers Spring transaction rollback
        doThrow(new RuntimeException("Simulated DB failure during startup"))
                .when(planetRepository).save(any(Planet.class));

        try {
            assertThrows(RuntimeException.class,
                    () -> worldStartupRunner.run(new DefaultApplicationArguments()));

            assertFalse(readinessService.isReady(), "Server must remain STARTING after transaction rollback");

            mockMvc.perform(get("/api/status"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.online").value(false));

            mockMvc.perform(get("/api/v1/planets/capital"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(jsonPath("$.code").value("SERVER_STARTING"));
        } finally {
            reset(planetRepository);
        }

        // 2. Run startup cleanly -> transaction commits -> afterCommit marks server READY
        worldStartupRunner.run(new DefaultApplicationArguments());
        assertTrue(readinessService.isReady(), "Server must become READY after successful transaction commit");

        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.online").value(true));
    }
}