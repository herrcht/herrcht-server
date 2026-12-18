package io.github.herrcht.apps.iam.repository;

import io.github.herrcht.apps.iam.domain.AccountSecurityToken;
import io.github.herrcht.apps.iam.domain.TokenPurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface AccountSecurityTokenRepository extends JpaRepository<AccountSecurityToken, UUID> {

    Optional<AccountSecurityToken> findFirstByUserIdAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
            UUID userId,
            TokenPurpose purpose
    );

    Optional<AccountSecurityToken> findFirstByPurposeAndTokenHashAndConsumedAtIsNullOrderByCreatedAtDesc(
            TokenPurpose purpose,
            String tokenHash
    );

    @Modifying
    @Query("""
            UPDATE AccountSecurityToken t
               SET t.consumedAt = :now
             WHERE t.userId = :userId
               AND t.purpose = :purpose
               AND t.consumedAt IS NULL
            """)
    int invalidateAllActiveForUserAndPurpose(
            @Param("userId") UUID userId,
            @Param("purpose") TokenPurpose purpose,
            @Param("now") OffsetDateTime now
    );
}