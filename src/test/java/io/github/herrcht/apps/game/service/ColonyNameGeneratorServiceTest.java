package io.github.herrcht.apps.game.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ColonyNameGeneratorServiceTest {

    @Test
    @DisplayName("Should generate valid colony names within length limits")
    void shouldGenerateValidColonyNames() {
        ColonyNameGeneratorService generator = new ColonyNameGeneratorService(new Random(42L));

        for (int i = 0; i < 50; i++) {
            String name = generator.generateName();
            assertNotNull(name);
            assertFalse(name.isBlank());
            assertTrue(name.length() >= 3 && name.length() <= 40,
                    "Generated name out of bounds: " + name);
            assertTrue(name.contains(" "), "Expected '<Root> <Suffix>' format, got: " + name);
        }
    }

    @Test
    @DisplayName("Should avoid colliding names using predicate and fallback with numeric tag when exhausted")
    void shouldGenerateUniqueNameWithFallback() {
        ColonyNameGeneratorService generator = new ColonyNameGeneratorService(new Random(123L));

        Set<String> existing = new HashSet<>();
        for (int i = 0; i < 30; i++) {
            String unique = generator.generateUniqueName(existing::contains);
            assertFalse(existing.contains(unique));
            existing.add(unique);
        }

        // Simulate all base combinations already taken
        String fallback = generator.generateUniqueName(_ -> true);
        assertTrue(fallback.matches(".+-\\d{3}$"), "Expected numeric fallback tag, got: " + fallback);
    }
}