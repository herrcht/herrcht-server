package io.github.herrcht.game.service;

import io.github.herrcht.game.domain.BuildingType;
import io.github.herrcht.game.domain.ResourceType;
import io.github.herrcht.shared.config.GameProperties;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.Map;

@Slf4j
@Component
public class BuildingCatalog {

    public record EconomyRules(
            double levelGrowthBase,
            double adminCenterSpeedBonusPerLevel,
            int minBuildDurationSeconds
    ) {}

    public record BuildingSpec(
            BuildingType type,
            Map<ResourceType, BigDecimal> baseResourceCosts,
            BigDecimal baseCreditCost,
            int baseBuildSeconds,
            double costMultiplier,
            double timeMultiplier,
            int baseEnergyProduction,
            int baseEnergyConsumption,
            Map<ResourceType, BigDecimal> baseProductionPerHour,
            Map<ResourceType, BigDecimal> baseConsumptionPerHour,
            BigDecimal baseStorageBonus,
            BigDecimal baseHousingBonus,
            BigDecimal baseJobSlots,
            BigDecimal creditPerWorkerPerHour,
            EconomyRules rules
    ) {
        public BigDecimal scaleLinearExp(BigDecimal base, int level) {
            if (level <= 0 || base.compareTo(BigDecimal.ZERO) == 0) {
                return BigDecimal.ZERO;
            }
            double factor = level * Math.pow(rules.levelGrowthBase(), level - 1);
            return base.multiply(BigDecimal.valueOf(factor)).setScale(4, RoundingMode.HALF_UP);
        }

        public int scaleEnergy(int base, int level) {
            if (level <= 0 || base == 0) {
                return 0;
            }
            return (int) Math.round(base * level * Math.pow(rules.levelGrowthBase(), level - 1));
        }

        public Map<ResourceType, BigDecimal> upgradeResourceCosts(int currentLevel, BigDecimal corruptionRate) {
            double levelFactor = Math.pow(costMultiplier, currentLevel);
            BigDecimal corruptionFactor = BigDecimal.ONE.add(corruptionRate);
            Map<ResourceType, BigDecimal> result = new EnumMap<>(ResourceType.class);
            baseResourceCosts.forEach((res, base) -> {
                BigDecimal scaled = base
                        .multiply(BigDecimal.valueOf(levelFactor))
                        .multiply(corruptionFactor)
                        .setScale(0, RoundingMode.CEILING);
                result.put(res, scaled);
            });
            return result;
        }

        public BigDecimal upgradeCreditCost(int currentLevel, BigDecimal corruptionRate) {
            double levelFactor = Math.pow(costMultiplier, currentLevel);
            BigDecimal corruptionFactor = BigDecimal.ONE.add(corruptionRate);
            return baseCreditCost
                    .multiply(BigDecimal.valueOf(levelFactor))
                    .multiply(corruptionFactor)
                    .setScale(0, RoundingMode.CEILING);
        }

        public long upgradeDurationSeconds(int currentLevel, int adminCenterLevel,
                                           BigDecimal corruptionRate, double acceleration) {
            double rawSeconds = baseBuildSeconds * Math.pow(timeMultiplier, currentLevel);
            double adminSpeedBonus = 1.0 + (rules.adminCenterSpeedBonusPerLevel() * Math.max(0, adminCenterLevel));
            double corruptionPenalty = 1.0 + corruptionRate.doubleValue();
            double accelerated = ((rawSeconds / adminSpeedBonus) * corruptionPenalty) / acceleration;
            return Math.max(rules.minBuildDurationSeconds(), (long) Math.ceil(accelerated));
        }
    }

    @Getter
    private final EconomyRules rules;
    private final Map<BuildingType, BuildingSpec> specs = new EnumMap<>(BuildingType.class);

    public BuildingCatalog() {
        this(defaultProperties());
    }

    @Autowired
    public BuildingCatalog(GameProperties gameProperties) {
        GameProperties.EconomyConfig economy = gameProperties.getEconomy();
        GameProperties.EconomyRulesConfig rulesCfg = economy.getRules();
        this.rules = new EconomyRules(
                rulesCfg.getLevelGrowthBase(),
                rulesCfg.getAdminCenterSpeedBonusPerLevel(),
                rulesCfg.getMinBuildDurationSeconds()
        );

        Map<String, GameProperties.BuildingConfig> configuredBuildings = economy.getBuildings();
        Map<String, GameProperties.BuildingConfig> fallbackDefaults = GameProperties.EconomyConfig.defaultBuildings();

        for (BuildingType type : BuildingType.values()) {
            GameProperties.BuildingConfig cfg = configuredBuildings.getOrDefault(
                    type.name(), fallbackDefaults.get(type.name()));
            register(new BuildingSpec(
                    type,
                    toResourceMap(cfg.getBaseResourceCosts()),
                    cfg.getBaseCreditCost(),
                    cfg.getBaseBuildSeconds(),
                    cfg.getCostMultiplier(),
                    cfg.getTimeMultiplier(),
                    cfg.getBaseEnergyProduction(),
                    cfg.getBaseEnergyConsumption(),
                    toResourceMap(cfg.getBaseProductionPerHour()),
                    toResourceMap(cfg.getBaseConsumptionPerHour()),
                    cfg.getBaseStorageBonus(),
                    cfg.getBaseHousingBonus(),
                    cfg.getBaseJobSlots(),
                    cfg.getCreditPerWorkerPerHour(),
                    this.rules
            ));
        }
    }

    private static GameProperties defaultProperties() {
        GameProperties props = new GameProperties();
        props.sanitize();
        return props;
    }

    private static Map<ResourceType, BigDecimal> toResourceMap(Map<String, BigDecimal> raw) {
        if (raw == null || raw.isEmpty()) {
            return Map.of();
        }
        Map<ResourceType, BigDecimal> map = new EnumMap<>(ResourceType.class);
        raw.forEach((key, val) -> {
            try {
                ResourceType resType = ResourceType.valueOf(key.trim().toUpperCase());
                if (val != null && val.compareTo(BigDecimal.ZERO) > 0) {
                    map.put(resType, val);
                }
            } catch (IllegalArgumentException ignored) {
                log.warn("Configuration warning [INVALID_RESOURCE_KEY]: resourceKey={}", key);
            }
        });
        return map.isEmpty() ? Map.of() : Map.copyOf(map);
    }

    private void register(BuildingSpec spec) {
        specs.put(spec.type(), spec);
    }

    public BuildingSpec get(BuildingType type) {
        return specs.get(type);
    }

    public Map<BuildingType, BuildingSpec> all() {
        return Map.copyOf(specs);
    }
}