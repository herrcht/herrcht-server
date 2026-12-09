package io.github.herrcht.planet.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "herrcht.game.economy.rules.level-growth-base=1.15",
        "herrcht.game.economy.rules.admin-center-speed-bonus-per-level=0.09",
        "herrcht.game.economy.rules.min-build-duration-seconds=4",
        "herrcht.game.economy.buildings.POWER_PLANT.base-energy-production=55"
})
class EconomyControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Should return configured economy rules and all 10 building specs on /api/economy/coefficients")
    void shouldReturnConfiguredEconomyCoefficients() throws Exception {
        mockMvc.perform(get("/api/economy/coefficients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rules.levelGrowthBase").value(1.15))
                .andExpect(jsonPath("$.rules.adminCenterSpeedBonusPerLevel").value(0.09))
                .andExpect(jsonPath("$.rules.minBuildDurationSeconds").value(4))
                .andExpect(jsonPath("$.buildings.length()").value(10))
                .andExpect(jsonPath("$.buildings[0].type").value("ADMINISTRATIVE_CENTER"))
                .andExpect(jsonPath("$.buildings[0].baseResourceCosts.CONSTRUCTION_MATERIALS").value(120))
                .andExpect(jsonPath("$.buildings[0].baseResourceCosts.MINERALS").value(40))
                .andExpect(jsonPath("$.buildings[2].type").value("POWER_PLANT"))
                .andExpect(jsonPath("$.buildings[2].baseEnergyProduction").value(55));
    }
}