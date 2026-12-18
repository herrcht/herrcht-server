package io.github.herrcht.apps.iam.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "user_nickname_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserNicknameHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "old_nickname", nullable = false, updatable = false, length = 50)
    private String oldNickname;

    @Column(name = "new_nickname", nullable = false, updatable = false, length = 50)
    private String newNickname;

    @Column(name = "administrative", nullable = false, updatable = false)
    private boolean administrative;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private OffsetDateTime changedAt;

    @Column(name = "quarantine_until", nullable = false, updatable = false)
    private OffsetDateTime quarantineUntil;
}