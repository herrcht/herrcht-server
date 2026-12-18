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

@Entity
@Table(name = "civilizations")
@Setter
@Getter
public class Civilization {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "credits", nullable = false, precision = 20, scale = 4)
    private BigDecimal credits;

    @Column(name = "capital_planet_id")
    private UUID capitalPlanetId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Civilization() {
    }

    public Civilization(UUID userId, BigDecimal initialCredits, Instant now) {
        this.userId = userId;
        this.credits = initialCredits;
        this.createdAt = now;
        this.updatedAt = now;
    }
}