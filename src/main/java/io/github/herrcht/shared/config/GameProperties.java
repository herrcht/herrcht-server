package io.github.herrcht.shared.config;

import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
@ConfigurationProperties(prefix = "herrcht.game")
@Getter
@Setter
public class GameProperties {

    private static final Set<Double> ALLOWED_ACCELERATIONS = Set.of(0.5, 1.0, 2.0, 3.0);

    private double acceleration = 1.0;
    private StarterConfig starter = new StarterConfig();

    @PostConstruct
    public void sanitize() {
        if (!ALLOWED_ACCELERATIONS.contains(acceleration)) {
            log.warn("Invalid herrcht.game.acceleration ({}). Allowed values are {}. Falling back to 1.0.",
                    acceleration, ALLOWED_ACCELERATIONS);
            this.acceleration = 1.0;
        }
        starter.sanitize();
    }

    @Getter
    @Setter
    public static class StarterConfig {
        public static final BigDecimal MIN_CREDITS = new BigDecimal("100");
        public static final BigDecimal MAX_CREDITS = new BigDecimal("50000");
        public static final BigDecimal MIN_RESOURCE = new BigDecimal("150");
        public static final BigDecimal MAX_RESOURCE = new BigDecimal("50000");
        public static final BigDecimal MIN_POPULATION = new BigDecimal("50");
        public static final BigDecimal MAX_POPULATION = new BigDecimal("5000");

        private BigDecimal credits = new BigDecimal("500");
        private BigDecimal food = new BigDecimal("300");
        private BigDecimal water = new BigDecimal("300");
        private BigDecimal constructionMaterials = new BigDecimal("400");
        private BigDecimal minerals = new BigDecimal("250");
        private BigDecimal population = new BigDecimal("100");

        private List<String> buildings = List.of(
                "ADMINISTRATIVE_CENTER",
                "HOUSING",
                "POWER_PLANT",
                "WATER_TREATMENT_PLANT",
                "HYDROPONIC_FARM",
                "MINING_COMPLEX",
                "MATERIAL_FACTORY"
        );

        public void sanitize() {
            this.credits = clamp(credits, MIN_CREDITS, MAX_CREDITS, new BigDecimal("500"));
            this.food = clamp(food, MIN_RESOURCE, MAX_RESOURCE, new BigDecimal("300"));
            this.water = clamp(water, MIN_RESOURCE, MAX_RESOURCE, new BigDecimal("300"));
            this.constructionMaterials = clamp(constructionMaterials, MIN_RESOURCE, MAX_RESOURCE, new BigDecimal("400"));
            this.minerals = clamp(minerals, MIN_RESOURCE, MAX_RESOURCE, new BigDecimal("250"));
            this.population = clamp(population, MIN_POPULATION, MAX_POPULATION, new BigDecimal("100"));

            Set<String> normalized = new LinkedHashSet<>();
            normalized.add("ADMINISTRATIVE_CENTER"); // Obrigatório no nível 1
            if (buildings != null) {
                for (String b : buildings) {
                    if (b != null && !b.isBlank()) {
                        normalized.add(b.trim().toUpperCase());
                    }
                }
            }
            this.buildings = List.copyOf(normalized);
        }

        private static BigDecimal clamp(BigDecimal value, BigDecimal min, BigDecimal max, BigDecimal fallback) {
            if (value == null) return fallback;
            if (value.compareTo(min) < 0) return min;
            if (value.compareTo(max) > 0) return max;
            return value;
        }
    }
}