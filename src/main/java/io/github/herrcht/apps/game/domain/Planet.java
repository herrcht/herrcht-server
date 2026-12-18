package io.github.herrcht.apps.game.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter
@Entity
@Table(name = "planets")
public class Planet {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "civilization_user_id", nullable = false, updatable = false)
    private UUID civilizationUserId;

    @Setter
    @Column(name = "name", nullable = false, length = 60)
    private String name;

    @Setter
    @Column(name = "population", nullable = false, precision = 20, scale = 4)
    private BigDecimal population;

    @Setter
    @Column(name = "morale", nullable = false, precision = 6, scale = 2)
    private BigDecimal morale;

    @Setter
    @Column(name = "corruption", nullable = false, precision = 6, scale = 4)
    private BigDecimal corruption;

    @Setter
    @Column(name = "last_updated_at", nullable = false)
    private Instant lastUpdatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Planet() {
    }

    public Planet(UUID id, UUID civilizationUserId, String name,
                  BigDecimal initialPopulation, Instant now) {
        this.id = id;
        this.civilizationUserId = civilizationUserId;
        this.name = name;
        this.population = initialPopulation;
        this.morale = new BigDecimal("75.00");
        this.corruption = BigDecimal.ZERO;
        this.lastUpdatedAt = now;
        this.createdAt = now;
    }
}