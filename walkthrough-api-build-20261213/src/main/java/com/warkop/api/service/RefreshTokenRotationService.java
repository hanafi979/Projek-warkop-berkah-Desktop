package com.warkop.api.service;

import com.warkop.api.dto.TokenRefreshResponse;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.RefreshTokenRecord;
import com.warkop.api.repository.RefreshTokenRepository;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Performs exactly one refresh-token rotation in a database transaction. */
@Service
public class RefreshTokenRotationService {

    public static final int SESSION_ABSOLUTE_DAYS = 30;
    public static final int SESSION_IDLE_DAYS = 7;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtTokenService jwtTokenService;

    public RefreshTokenRotationService(RefreshTokenRepository refreshTokenRepository,
            JwtTokenService jwtTokenService) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional
    public Optional<TokenRefreshResponse> rotate(String rawRefreshToken) {
        byte[] tokenBytes = decodeRefreshToken(rawRefreshToken);
        if (tokenBytes == null) {
            return Optional.empty();
        }

        LocalDateTime now = utcNow();
        RefreshTokenRecord oldRecord = refreshTokenRepository
                .findByTokenHashForUpdate(sha256(tokenBytes)).orElse(null);
        if (oldRecord == null) {
            return Optional.empty();
        }

        if (oldRecord.getUsedAt() != null) {
            refreshTokenRepository.revokeAllBySessionId(
                    oldRecord.getSessionId(), now, "reuse");
            refreshTokenRepository.markAllBySessionIdAsReuse(oldRecord.getSessionId());
            return Optional.empty();
        }
        if (oldRecord.getRevokedAt() != null || !now.isBefore(oldRecord.getExpiresAt())) {
            return Optional.empty();
        }

        List<RefreshTokenRecord> generations = refreshTokenRepository
                .findAllBySessionIdOrderByCreatedAtAsc(oldRecord.getSessionId());
        if (generations.isEmpty()) {
            return Optional.empty();
        }
        LocalDateTime sessionStartedAt = generations.stream()
                .map(RefreshTokenRecord::getCreatedAt)
                .min(Comparator.naturalOrder()).orElse(oldRecord.getCreatedAt());
        LocalDateTime lastActivityAt = generations.stream()
                .map(RefreshTokenRecord::getCreatedAt)
                .max(Comparator.naturalOrder()).orElse(oldRecord.getCreatedAt());
        LocalDateTime absoluteExpiry = sessionStartedAt.plusDays(SESSION_ABSOLUTE_DAYS);
        if (!now.isBefore(absoluteExpiry)
                || Duration.between(lastActivityAt, now).compareTo(
                        Duration.ofDays(SESSION_IDLE_DAYS)) >= 0) {
            return Optional.empty();
        }

        Pegawai pegawai = oldRecord.getPegawai();
        if (!Boolean.TRUE.equals(pegawai.getAktif())) {
            refreshTokenRepository.revokeAllBySessionId(
                    oldRecord.getSessionId(), now, "pegawai_nonaktif");
            return Optional.empty();
        }

        byte[] newRefreshTokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(newRefreshTokenBytes);
        RefreshTokenRecord newRecord = new RefreshTokenRecord();
        newRecord.setSessionId(oldRecord.getSessionId());
        newRecord.setPegawai(pegawai);
        newRecord.setTokenHash(sha256(newRefreshTokenBytes));
        newRecord.setCreatedAt(now);
        newRecord.setExpiresAt(absoluteExpiry);

        // Mark old token used, insert replacement, then link both records.
        // All operations share this transaction and roll back together.
        oldRecord.setUsedAt(now);
        refreshTokenRepository.saveAndFlush(oldRecord);
        RefreshTokenRecord savedNewRecord = refreshTokenRepository.saveAndFlush(newRecord);
        oldRecord.setReplacedBy(savedNewRecord);
        refreshTokenRepository.save(oldRecord);

        String newAccessToken = jwtTokenService.createAccessToken(
                pegawai.getIdPegawai(), pegawai.getPeran(), oldRecord.getSessionId());
        String newRawToken = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(newRefreshTokenBytes);
        return Optional.of(new TokenRefreshResponse(newAccessToken, newRawToken,
                JwtTokenService.ACCESS_TOKEN_LIFETIME.toSeconds()));
    }

    private byte[] decodeRefreshToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.length() != 43) {
            return null;
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(rawRefreshToken);
            if (decoded.length != 32 || !Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(decoded).equals(rawRefreshToken)) {
                return null;
            }
            return decoded;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private byte[] sha256(byte[] value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 tidak tersedia.", ex);
        }
    }

    private LocalDateTime utcNow() {
        return LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
    }
}
