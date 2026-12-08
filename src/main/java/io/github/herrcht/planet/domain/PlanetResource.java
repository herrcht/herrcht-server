package io.github.herrcht.planet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;


@Entity
@Table(name = "planet_resources")
@Getter
@Setter
public class PlanetResource {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "planet_id", nullable = false, updatable = false)
    private UUID planetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type", nullable = false, length = 40)
    private ResourceType resourceType;

    @Column(name = "amount", nullable = false, precision = 20, scale = 4)
    private BigDecimal amount;

    @Column(name = "production_per_hour", nullable = false, precision = 20, scale = 4)
    private BigDecimal productionPerHour;

    @Column(name = "consumption_per_hour", nullable = false, precision = 20, scale = 4)
    private BigDecimal consumptionPerHour;

    @Column(name = "storage_capacity", nullable = false, precision = 20, scale = 4)
    private BigDecimal storageCapacity;

    protected PlanetResource() {
    }

    public PlanetResource(UUID id, UUID planetId, ResourceType resourceType,
                          BigDecimal amount, BigDecimal productionPerHour,
                          BigDecimal consumptionPerHour, BigDecimal storageCapacity) {
        this.id = id;
        this.planetId = planetId;
        this.resourceType = resourceType;
        this.amount = amount;
        this.productionPerHour = productionPerHour;
        this.consumptionPerHour = consumptionPerHour;
        this.storageCapacity = storageCapacity;
    }
}