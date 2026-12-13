package io.github.herrcht.game.web;

import io.github.herrcht.game.repository.CivilizationRepository;
import io.github.herrcht.game.repository.PlanetBuildingRepository;
import io.github.herrcht.game.repository.PlanetRepository;
import io.github.herrcht.game.repository.PlanetResourceRepository;
import io.github.herrcht.game.repository.ScheduledEventRepository;
import io.github.herrcht.game.service.ColonyNameGeneratorService;
import io.github.herrcht.game.web.dto.ChangePlanet;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.iam.web.dto.LoginRequest;
import io.github.herrcht.iam.web.dto.RegisterRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlanetIntegrationTest {

    private static final long TEST_SEED = 42L;
    private static final String EXPECTED_GENERATED_NAME =
            new ColonyNameGeneratorService(new Random(TEST_SEED)).generateName();

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ScheduledEventRepository scheduledEventRepository;

    @Autowired
    private PlanetBuildingRepository planetBuildingRepository;

    @Autowired
    private PlanetResourceRepository planetResourceRepository;

    @Autowired
    private PlanetRepository planetRepository;

    @Autowired
    private CivilizationRepository civilizationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanup() {
        scheduledEventRepository.deleteAll();
        planetBuildingRepository.deleteAll();
        planetResourceRepository.deleteAll();
        planetRepository.deleteAll();
        civilizationRepository.deleteAll();
        userRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM SPRING_SESSION");
    }

    @Test
    @DisplayName("Should initialize capital game with generated name, start building upgrade, and enforce RFC 9457 conflict on concurrent build")
    void shouldManageCapitalAndBuildingUpgrades() throws Exception {
        // 1. Unauthenticated access returns 401 RFC 9457
        mockMvc.perform(get("/api/planets/capital"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        // 2. Register and login to obtain X-Auth-Token
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Arquiteto", "arch@herrcht.io", "senhaForte123"))))
                .andExpect(status().isCreated());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("arch@herrcht.io", "senhaForte123"))))
                .andExpect(status().isOk())
                .andReturn();

        String token = loginResult.getResponse().getHeader("X-Auth-Token");
        assertNotNull(token);

        // 3. Get capital auto-initializes civilization and starter game
        MvcResult capitalResult = mockMvc.perform(get("/api/planets/capital")
                        .header("X-Auth-Token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planet.name").value(EXPECTED_GENERATED_NAME))
                .andExpect(jsonPath("$.planet.isCapital").value(true))
                .andExpect(jsonPath("$.resources.length()").value(4))
                .andExpect(jsonPath("$.buildings.length()").value(10))
                .andReturn();

        JsonNode capitalJson = objectMapper.readTree(capitalResult.getResponse().getContentAsString());
        String planetId = capitalJson.get("planet").get("id").asString();

        // 4. Start WAREHOUSE upgrade -> schedules BUILDING_COMPLETE event
        mockMvc.perform(post("/api/planets/{planetId}/buildings/WAREHOUSE/upgrade", planetId)
                        .header("X-Auth-Token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingEvents[?(@.eventType == 'BUILDING_COMPLETE')]").isNotEmpty());

        // 5. Concurrent upgrade on same game returns 409 RFC 9457
        mockMvc.perform(post("/api/planets/{planetId}/buildings/HOUSING/upgrade", planetId)
                        .header("X-Auth-Token", token))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("BUILDING_UPGRADE_IN_PROGRESS"));

        // 6. Rename colony -> updates game name and rejects invalid names with 400
        mockMvc.perform(patch("/api/planets/{planetId}", planetId)
                        .header("X-Auth-Token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePlanet("Nova Aurelia"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planet.name").value("Nova Aurelia"));

        mockMvc.perform(patch("/api/planets/{planetId}", planetId)
                        .header("X-Auth-Token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePlanet("X"))))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
    }

    @TestConfiguration
    static class DeterministicNameGeneratorConfig {
        @Bean
        @Primary
        ColonyNameGeneratorService deterministicColonyNameGenerator() {
            return new ColonyNameGeneratorService(new Random(TEST_SEED));
        }
    }
}