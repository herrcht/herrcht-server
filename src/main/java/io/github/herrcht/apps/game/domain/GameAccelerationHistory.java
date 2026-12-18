package io.github.herrcht.apps.game.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "game_acceleration_history")
@Getter
@NoArgsConstructor
public class GameAccelerationHistory {

    @Id
    private UUID id;

    @Column(name = "acceleration", nullable = false)
    private double acceleration;

    @Column(name = "previous_acceleration")
    private Double previousAcceleration;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    public GameAccelerationHistory(UUID id, double acceleration, Double previousAcceleration, Instant recordedAt) {
        this.id = id;
        this.acceleration = acceleration;
        this.previousAcceleration = previousAcceleration;
        this.recordedAt = recordedAt;
    }
}