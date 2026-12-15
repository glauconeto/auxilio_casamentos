package com.auxiliocasamento.auth.domain;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    List<RefreshToken> findByUserIdAndRevokedAtIsNull(UUID userId);

    long countByUserId(UUID userId);

    long deleteByExpiresAtBefore(OffsetDateTime instant);

    /**
     * Revoga o token somente se ele ainda não estiver revogado, em um único {@code UPDATE}: entre
     * rotações simultâneas do mesmo token, o banco deixa passar uma só.
     *
     * @return 1 se este chamador revogou o token; 0 se ele já estava revogado
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update RefreshToken t set t.revokedAt = :revokedAt where t.id = :id and t.revokedAt is null")
    int revokeIfActive(@Param("id") UUID id, @Param("revokedAt") OffsetDateTime revokedAt);
}
