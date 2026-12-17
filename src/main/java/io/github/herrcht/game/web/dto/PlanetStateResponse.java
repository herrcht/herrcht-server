package io.github.herrcht.game.web.dto;

import io.github.herrcht.game.domain.*;
import io.github.herrcht.game.service.BuildingCatalog;
import io.github.herrcht.game.service.PlanetService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Payload de resposta da API com o estado completo do planeta,
 * incluindo indicadores econômicos reais da cadeia produtiva em 4 camadas.
 */
public record PlanetStateResponse(
        CivilizationDto civilization,
        PlanetDto planet,
        double acceleration,
        BigDecimal productionFactor,
        EnergyDto energy,
        AdministrativeDto administrative,
        WorkforceDto workforce,
        List<ResourceDto> resources,
        List<BuildingDto> buildings,
        List<ScheduledEventDto> pendingEvents,
        Instant serverNow
) {
    /**
     * Indicadores de capacidade, complexidade e eficiência administrativa (0.0 a 1.0).
     */
    public record AdministrativeDto(
            BigDecimal capacity,
            BigDecimal complexity,
            BigDecimal efficiency
    ) {}
    /**
     * Dados globais da civilização do jogador.
     */
    public record CivilizationDto(
            UUID userId,
            BigDecimal credits,
            UUID capitalPlanetId
    ) {}

    /**
     * Dados demográficos e administrativos do planeta (incluindo corrupção).
     */
    public record PlanetDto(
            UUID id,
            String name,
            boolean isCapital,
            BigDecimal population,
            BigDecimal morale,
            BigDecimal corruption,
            Instant lastUpdatedAt
    ) {}

    /**
     * Balanço energético em TW (4 casas decimais) e eficiência (0.0 a 1.0).
     */
    public record EnergyDto(
            BigDecimal production,
            BigDecimal consumption,
            BigDecimal net,
            double efficiency
    ) {}

    /**
     * Resumo de habitação, empregos e geração de créditos da força de trabalho.
     */
    public record WorkforceDto(
            BigDecimal housingCapacity,
            BigDecimal totalJobSlots,
            BigDecimal employedPopulation,
            double employmentRate,
            BigDecimal grossCreditsPerHour,
            BigDecimal netCreditsPerHour
    ) {}

    /**
     * Estado de um recurso físico armazenado e suas taxas horárias.
     *
     * <ul>
     *   <li>{@code productionPerHour}: taxa nominal/base somada das construções.</li>
     *   <li>{@code effectiveProductionPerHour}: taxa real após energia, insumos e fator de produção.</li>
     *   <li>{@code supplyRatio}: disponibilidade de suprimento (1.0 se há estoque ou cobertura total).</li>
     *   <li>{@code netPerHour}: saldo líquido real ({@code effectiveProductionPerHour - consumptionPerHour}).</li>
     * </ul>
     */
    public record ResourceDto(
            ResourceType type,
            BigDecimal amount,
            BigDecimal productionPerHour,
            BigDecimal effectiveProductionPerHour,
            BigDecimal consumptionPerHour,
            BigDecimal netPerHour,
            BigDecimal supplyRatio,
            BigDecimal storageCapacity
    ) {}

    /**
     * Situação atual de uma construção e projeção de custos/tempo do próximo nível.
     */
    public record BuildingDto(
            BuildingType type,
            int currentLevel,
            int nextLevel,
            BigDecimal upgradeCreditCost,
            Map<ResourceType, BigDecimal> upgradeResourceCosts,
            long upgradeDurationSeconds
    ) {}

    /**
     * Evento agendado pendente associado ao planeta.
     */
    public record ScheduledEventDto(
            UUID id,
            EventType eventType,
            String payload,
            Instant executeAt
    ) {}

    // =========================================================================
    // Mapeamento a partir do PlanetSnapshot
    // =========================================================================

    /**
     * Converte um {@link PlanetService.PlanetSnapshot} em DTO de resposta HTTP,
     * apenas formatando e projetando custos de upgrade sem duplicar lógica econômica.
     */
    public static PlanetStateResponse from(PlanetService.PlanetSnapshot snapshot, BuildingCatalog catalog) {
        var civ = snapshot.civilization();
        var planet = snapshot.planet();
        var energy = snapshot.energy();
        var admin = snapshot.administrative();
        var wf = snapshot.workforce();
        var chain = snapshot.chain();

        // Recursos já com produção efetiva e supplyRatio vindos do motor de cadeia produtiva
        List<ResourceDto> resourceDtos = snapshot.resources().stream()
                .map(r -> toResourceDto(
                        r,
                        chain.effectiveProductionPerHour().getOrDefault(r.getResourceType(), BigDecimal.ZERO),
                        chain.supplyRatios().getOrDefault(r.getResourceType(), BigDecimal.ONE)
                ))
                .toList();

        // Projeção de upgrade de todas as construções usando a corrupção atual do planeta
        int adminLevel = snapshot.buildingLevels().getOrDefault(BuildingType.ADMINISTRATIVE_CENTER, 1);
        List<BuildingDto> buildingDtos = Arrays.stream(BuildingType.values())
                .map(type -> toBuildingDto(type, snapshot, catalog, adminLevel))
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
                snapshot.productionFactor(),
                new EnergyDto(energy.production(), energy.consumption(), energy.net(), energy.efficiency()),
                new AdministrativeDto(admin.capacity(), admin.complexity(), admin.efficiency()),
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

    private static ResourceDto toResourceDto(PlanetResource resource,
                                             BigDecimal effectiveProduction,
                                             BigDecimal supplyRatio) {
        BigDecimal scaledEffectiveProd = effectiveProduction.setScale(4, RoundingMode.HALF_UP);
        BigDecimal net = scaledEffectiveProd
                .subtract(resource.getConsumptionPerHour())
                .setScale(4, RoundingMode.HALF_UP);

        return new ResourceDto(
                resource.getResourceType(),
                resource.getAmount(),
                resource.getProductionPerHour(),
                scaledEffectiveProd,
                resource.getConsumptionPerHour(),
                net,
                supplyRatio.setScale(4, RoundingMode.HALF_UP),
                resource.getStorageCapacity()
        );
    }

    private static BuildingDto toBuildingDto(BuildingType type,
                                             PlanetService.PlanetSnapshot snapshot,
                                             BuildingCatalog catalog,
                                             int adminLevel) {
        int currentLevel = snapshot.buildingLevels().getOrDefault(type, 0);
        BigDecimal corruption = snapshot.planet().getCorruption();
        BuildingCatalog.BuildingSpec spec = catalog.get(type);

        return new BuildingDto(
                type,
                currentLevel,
                currentLevel + 1,
                spec.upgradeCreditCost(currentLevel, corruption),
                spec.upgradeResourceCosts(currentLevel, corruption),
                spec.upgradeDurationSeconds(currentLevel, adminLevel, corruption, snapshot.acceleration())
        );
    }

    private static ScheduledEventDto toEventDto(ScheduledEvent ev) {
        return new ScheduledEventDto(ev.getId(), ev.getEventType(), ev.getPayload(), ev.getExecuteAt());
    }
}