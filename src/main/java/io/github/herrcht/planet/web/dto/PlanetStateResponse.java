package io.github.herrcht.planet.web.dto;

import io.github.herrcht.planet.domain.BuildingType;
import io.github.herrcht.planet.domain.EventType;
import io.github.herrcht.planet.domain.PlanetResource;
import io.github.herrcht.planet.domain.ResourceType;
import io.github.herrcht.planet.domain.ScheduledEvent;
import io.github.herrcht.planet.service.BuildingCatalog;
import io.github.herrcht.planet.service.PlanetEconomyService;
import io.github.herrcht.planet.service.PlanetService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record PlanetStateResponse(
        CivilizationDto civilization,
        PlanetDto planet,
        double acceleration,
        EnergyDto energy,
        WorkforceDto workforce,
        List<ResourceDto> resources,
        List<BuildingDto> buildings,
        List<ScheduledEventDto> pendingEvents,
        Instant serverNow
) {
    public record CivilizationDto(
            UUID userId,
            BigDecimal credits,
            UUID capitalPlanetId
    ) {}

    public record PlanetDto(
            UUID id,
            String name,
            boolean isCapital,
            BigDecimal population,
            BigDecimal morale,
            BigDecimal corruption,
            Instant lastUpdatedAt
    ) {}

    public record EnergyDto(
            int production,
            int consumption,
            int net,
            double efficiency
    ) {}

    public record WorkforceDto(
            BigDecimal housingCapacity,
            BigDecimal totalJobSlots,
            BigDecimal employedPopulation,
            double employmentRate,
            BigDecimal grossCreditsPerHour,
            BigDecimal netCreditsPerHour
    ) {}

    public record ResourceDto(
            ResourceType type,
            BigDecimal amount,
            BigDecimal productionPerHour,
            BigDecimal consumptionPerHour,
            BigDecimal netPerHour,
            BigDecimal storageCapacity
    ) {}

    public record BuildingDto(
            BuildingType type,
            int currentLevel,
            int nextLevel,
            BigDecimal upgradeCreditCost,
            Map<ResourceType, BigDecimal> upgradeResourceCosts,
            long upgradeDurationSeconds
    ) {}

    public record ScheduledEventDto(
            UUID id,
            EventType eventType,
            String payload,
            Instant executeAt
    ) {}

    public static PlanetStateResponse from(PlanetService.PlanetSnapshot snapshot, BuildingCatalog catalog) {
        var civ = snapshot.civilization();
        var planet = snapshot.planet();
        var energy = snapshot.energy();
        var wf = snapshot.workforce();

        double eff = energy.efficiency();
        List<ResourceDto> resourceDtos = snapshot.resources().stream()
                .map(r -> toResourceDto(r, eff))
                .toList();

        int adminLevel = snapshot.buildingLevels().getOrDefault(BuildingType.ADMINISTRATIVE_CENTER, 1);
        List<BuildingDto> buildingDtos = Arrays.stream(BuildingType.values())
                .map(type -> {
                    int lvl = snapshot.buildingLevels().getOrDefault(type, 0);
                    BuildingCatalog.BuildingSpec spec = catalog.get(type);
                    return new BuildingDto(
                            type,
                            lvl,
                            lvl + 1,
                            spec.upgradeCreditCost(lvl, planet.getCorruption()),
                            spec.upgradeResourceCosts(lvl, planet.getCorruption()),
                            spec.upgradeDurationSeconds(lvl, adminLevel, planet.getCorruption(), snapshot.acceleration())
                    );
                })
                .toList();

        List<ScheduledEventDto> eventDtos = snapshot.pendingEvents().stream()
                .map(PlanetStateResponse::toEventDto)
                .toList();

        return new PlanetStateResponse(
                new CivilizationDto(civ.getUserId(), civ.getCredits(), civ.getCapitalPlanetId()),
                new PlanetDto(
                        planet.getId(),
                        planet.getName(),
                        snapshot.isCapital(),
                        planet.getPopulation(),
                        planet.getMorale(),
                        planet.getCorruption(),
                        planet.getLastUpdatedAt()
                ),
                snapshot.acceleration(),
                new EnergyDto(energy.production(), energy.consumption(), energy.net(), energy.efficiency()),
                new WorkforceDto(
                        wf.housingCapacity(),
                        wf.totalJobSlots(),
                        wf.employedPopulation(),
                        wf.employmentRate(),
                        wf.grossCreditsPerHour(),
                        wf.netCreditsPerHour()
                ),
                resourceDtos,
                buildingDtos,
                eventDtos,
                snapshot.serverNow()
        );
    }

    private static ResourceDto toResourceDto(PlanetResource r, double efficiency) {
        BigDecimal effectiveProd = r.getProductionPerHour().multiply(BigDecimal.valueOf(efficiency));
        BigDecimal net = effectiveProd.subtract(r.getConsumptionPerHour());
        return new ResourceDto(
                r.getResourceType(),
                r.getAmount(),
                r.getProductionPerHour(),
                r.getConsumptionPerHour(),
                net,
                r.getStorageCapacity()
        );
    }

    private static ScheduledEventDto toEventDto(ScheduledEvent ev) {
        return new ScheduledEventDto(ev.getId(), ev.getEventType(), ev.getPayload(), ev.getExecuteAt());
    }
}