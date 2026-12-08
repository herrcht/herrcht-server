package io.github.herrcht.planet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Entity
@Table(name = "planet_buildings")
public class PlanetBuilding {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "planet_id", nullable = false, updatable = false)
    private UUID planetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "building_type", nullable = false, length = 50)
    private BuildingType buildingType;

    @Setter
    @Column(name = "level", nullable = false)
    private int level;

    protected PlanetBuilding() {
    }

    public PlanetBuilding(UUID id, UUID planetId, BuildingType buildingType, int level) {
        this.id = id;
        this.planetId = planetId;
        this.buildingType = buildingType;
        this.level = level;
    }

}