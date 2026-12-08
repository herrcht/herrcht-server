package io.github.herrcht.planet.web;

import io.github.herrcht.identity.web.dto.LoginRequest;
import io.github.herrcht.identity.web.dto.RegisterRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlanetIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Should initialize capital planet, start building upgrade, and enforce RFC 9457 conflict on concurrent build")
    void shouldManageCapitalAndBuildingUpgrades() throws Exception {
        // 1. Unauthenticated access returns 401 RFC 9457
        mockMvc.perform(get("/api/v1/planets/capital"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        // 2. Register and login to obtain X-Auth-Token
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Arquiteto", "arch@herrcht.io", "senhaForte123"))))
                .andExpect(status().isCreated());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("arch@herrcht.io", "senhaForte123"))))
                .andExpect(status().isOk())
                .andReturn();

        String token = loginResult.getResponse().getHeader("X-Auth-Token");
        assertNotNull(token);

        // 3. Get capital auto-initializes civilization and starter planet
        MvcResult capitalResult = mockMvc.perform(get("/api/v1/planets/capital")
                        .header("X-Auth-Token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planet.name").value("Primeira Colônia"))
                .andExpect(jsonPath("$.planet.isCapital").value(true))
                .andExpect(jsonPath("$.resources.length()").value(4))
                .andExpect(jsonPath("$.buildings.length()").value(10))
                .andReturn();

        JsonNode capitalJson = objectMapper.readTree(capitalResult.getResponse().getContentAsString());
        String planetId = capitalJson.get("planet").get("id").asString();

        // 4. Start WAREHOUSE upgrade -> schedules BUILDING_COMPLETE event
        mockMvc.perform(post("/api/v1/planets/{planetId}/buildings/WAREHOUSE/upgrade", planetId)
                        .header("X-Auth-Token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingEvents[?(@.eventType == 'BUILDING_COMPLETE')]").isNotEmpty());

        // 5. Concurrent upgrade on same planet returns 409 RFC 9457
        mockMvc.perform(post("/api/v1/planets/{planetId}/buildings/HOUSING/upgrade", planetId)
                        .header("X-Auth-Token", token))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("BUILDING_UPGRADE_IN_PROGRESS"));
    }
}