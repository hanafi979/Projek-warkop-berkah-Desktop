package com.warkop.api.repository;

import com.warkop.api.entity.RefreshTokenRecord;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface RefreshTokenRepository
        extends JpaRepository<RefreshTokenRecord, Long> {

    Optional<RefreshTokenRecord> findByTokenHash(byte[] tokenHash);

    List<RefreshTokenRecord> findAllBySessionIdOrderByCreatedAtAsc(byte[] sessionId);

    /**
     * Locks the token row by hash without filtering its lifecycle state.
     * Callers must inspect usedAt, revokedAt, and expiresAt after acquiring
     * the lock so previously used tokens remain detectable as reuse.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT token
            FROM RefreshTokenRecord token
            WHERE token.tokenHash = :tokenHash
            """)
    @Transactional
    Optional<RefreshTokenRecord> findByTokenHashForUpdate(
            @Param("tokenHash") byte[] tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT token
            FROM RefreshTokenRecord token
            WHERE token.tokenHash = :tokenHash
              AND token.usedAt IS NULL
              AND token.revokedAt IS NULL
              AND token.expiresAt > :now
            """)
    @Transactional
    Optional<RefreshTokenRecord> findActiveTokenForUpdate(
            @Param("tokenHash") byte[] tokenHash,
            @Param("now") LocalDateTime now);

    // These bulk updates clear the persistence context after execution;
    // callers must reload any RefreshTokenRecord they need to use afterward.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RefreshTokenRecord token
            SET token.revokedAt = :revokedAt,
                token.revokeReason = :reason
            WHERE token.sessionId = :sessionId
              AND token.revokedAt IS NULL
            """)
    @Transactional
    int revokeAllBySessionId(
            @Param("sessionId") byte[] sessionId,
            @Param("revokedAt") LocalDateTime revokedAt,
            @Param("reason") String reason);

    /**
     * Marks every generation in a compromised session as reuse-related,
     * including rows that were already revoked for another reason.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RefreshTokenRecord token
            SET token.revokeReason = 'reuse'
            WHERE token.sessionId = :sessionId
            """)
    @Transactional
    int markAllBySessionIdAsReuse(@Param("sessionId") byte[] sessionId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RefreshTokenRecord token
            SET token.revokedAt = :revokedAt,
                token.revokeReason = :reason
            WHERE token.pegawai.idPegawai = :idPegawai
              AND token.revokedAt IS NULL
            """)
    @Transactional
    int revokeAllByPegawaiId(
            @Param("idPegawai") Integer idPegawai,
            @Param("revokedAt") LocalDateTime revokedAt,
            @Param("reason") String reason);
}
