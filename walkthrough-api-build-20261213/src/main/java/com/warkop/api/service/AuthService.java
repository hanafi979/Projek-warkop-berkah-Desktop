package com.warkop.api.service;

import com.warkop.api.dto.LoginRequest;
import com.warkop.api.dto.LoginResponse;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.RefreshTokenRecord;
import com.warkop.api.exception.KredensialTidakValidException;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.RefreshTokenRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.dao.PessimisticLockingFailureException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    public static final int SESSION_ABSOLUTE_DAYS = RefreshTokenRotationService.SESSION_ABSOLUTE_DAYS;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final PegawaiRepository pegawaiRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final Pbkdf2PasswordVerifier passwordVerifier;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenRotationService rotationService;

    public AuthService(PegawaiRepository pegawaiRepository,
            RefreshTokenRepository refreshTokenRepository,
            Pbkdf2PasswordVerifier passwordVerifier,
            JwtTokenService jwtTokenService) {
        this(pegawaiRepository, refreshTokenRepository, passwordVerifier, jwtTokenService,
                new RefreshTokenRotationService(refreshTokenRepository, jwtTokenService));
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AuthService(PegawaiRepository pegawaiRepository,
            RefreshTokenRepository refreshTokenRepository,
            Pbkdf2PasswordVerifier passwordVerifier,
            JwtTokenService jwtTokenService,
            RefreshTokenRotationService rotationService) {
        this.pegawaiRepository = pegawaiRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordVerifier = passwordVerifier;
        this.jwtTokenService = jwtTokenService;
        this.rotationService = rotationService;
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        if (request == null || request.getUsername() == null
                || request.getUsername().isBlank() || request.getPassword() == null
                || request.getPassword().isBlank()
                || request.getPassword().length() > Pbkdf2PasswordVerifier.MAX_PASSWORD_LENGTH) {
            throw new KredensialTidakValidException();
        }

        Optional<Pegawai> found = pegawaiRepository.findByUsername(request.getUsername().trim());
        if (found.isEmpty()) {
            throw new KredensialTidakValidException();
        }
        Pegawai pegawai = found.get();
        if (!Boolean.TRUE.equals(pegawai.getAktif())
                || !passwordVerifier.verify(request.getPassword(), pegawai.getPasswordHash())) {
            throw new KredensialTidakValidException();
        }

        Instant now = Instant.now();
        LocalDateTime createdAt = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        LocalDateTime expiresAt = LocalDateTime.ofInstant(
                now.plusSeconds(SESSION_ABSOLUTE_DAYS * 24L * 60 * 60), ZoneOffset.UTC);
        byte[] sessionId = new byte[16];
        byte[] refreshTokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(sessionId);
        SECURE_RANDOM.nextBytes(refreshTokenBytes);

        byte[] refreshTokenHash = sha256(refreshTokenBytes);
        RefreshTokenRecord record = new RefreshTokenRecord();
        record.setSessionId(sessionId);
        record.setPegawai(pegawai);
        record.setTokenHash(refreshTokenHash);
        record.setCreatedAt(createdAt);
        record.setExpiresAt(expiresAt);
        refreshTokenRepository.save(record);

        String accessToken = jwtTokenService.createAccessToken(
                pegawai.getIdPegawai(), pegawai.getPeran(), sessionId);
        String refreshToken = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(refreshTokenBytes);
        return new LoginResponse(accessToken, refreshToken,
                JwtTokenService.ACCESS_TOKEN_LIFETIME.toSeconds(),
                pegawai.getIdPegawai(), pegawai.getNamaPegawai(), pegawai.getPeran());
    }

    /**
     * Rotates a refresh token atomically. An empty result is returned rather
     * than throwing so reuse revocations commit before the controller returns 401.
     */
    public Optional<com.warkop.api.dto.TokenRefreshResponse> refresh(String rawRefreshToken) {
        // A MariaDB deadlock victim is rolled back by the rotation transaction.
        // Retry outside that transaction so the new attempt can observe usedAt
        // and commit whole-session reuse revocation.
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return rotationService.rotate(rawRefreshToken);
            } catch (PessimisticLockingFailureException ex) {
                if (attempt == 1) {
                    throw ex;
                }
            }
        }
        throw new IllegalStateException("Rotasi refresh token gagal.");
    }

    /** Revokes refresh generations for the session in a valid access token. */
    @Transactional
    public void logout(String accessToken) {
        final Claims claims;
        try {
            claims = jwtTokenService.validateAccessToken(accessToken);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new KredensialTidakValidException();
        }

        final byte[] sessionId;
        try {
            String sid = claims.get("sid", String.class);
            sessionId = Base64.getUrlDecoder().decode(sid);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new KredensialTidakValidException();
        }
        if (sessionId.length != 16
                || !Base64.getUrlEncoder().withoutPadding().encodeToString(sessionId)
                        .equals(claims.get("sid", String.class))) {
            throw new KredensialTidakValidException();
        }
        revokeSession(sessionId);
    }

    /** Revokes a session whose sid has already been authenticated by Spring Security. */
    @Transactional
    public void logoutBySession(String sid) {
        if (sid == null) throw new KredensialTidakValidException();
        final byte[] sessionId;
        try {
            sessionId = Base64.getUrlDecoder().decode(sid);
        } catch (IllegalArgumentException ex) {
            throw new KredensialTidakValidException();
        }
        if (sessionId.length != 16
                || !Base64.getUrlEncoder().withoutPadding().encodeToString(sessionId).equals(sid)) {
            throw new KredensialTidakValidException();
        }
        revokeSession(sessionId);
    }

    private void revokeSession(byte[] sessionId) {
        refreshTokenRepository.revokeAllBySessionId(sessionId,
                LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC), "logout");
    }

    private byte[] sha256(byte[] value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 tidak tersedia.", ex);
        }
    }
}
