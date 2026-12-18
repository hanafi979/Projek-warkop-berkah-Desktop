package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.RefreshTokenRecord;
import com.warkop.api.exception.KredensialTidakValidException;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.RefreshTokenRepository;
import io.jsonwebtoken.Jwts;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class AuthRefreshUnitTest {

    private static final LocalDateTime NOW = LocalDateTime.now(ZoneOffset.UTC);
    private static final byte[] SID = new byte[16];

    @Test
    void rejectsUnknownExpiredIdleAndAbsoluteExpiredTokens() {
        RefreshTokenRepository repository = Mockito.mock(RefreshTokenRepository.class);
        AuthService service = service(repository);
        assertFalse(service.refresh(token(1)).isPresent());

        RefreshTokenRecord expired = record(tokenHash(token(2)), NOW.minusDays(31),
                NOW.minusNanos(1), true);
        when(repository.findByTokenHashForUpdate(Mockito.any(byte[].class)))
                .thenReturn(Optional.of(expired));
        assertFalse(service.refresh(token(2)).isPresent());

        RefreshTokenRecord idle = record(tokenHash(token(3)), NOW.minusDays(8),
                NOW.plusDays(22), true);
        when(repository.findByTokenHashForUpdate(Mockito.any(byte[].class)))
                .thenReturn(Optional.of(idle));
        when(repository.findAllBySessionIdOrderByCreatedAtAsc(Mockito.any(byte[].class)))
                .thenReturn(List.of(idle));
        assertFalse(service.refresh(token(3)).isPresent());

        RefreshTokenRecord absoluteCurrent = record(tokenHash(token(4)), NOW.minusDays(1),
                NOW.plusDays(29), true);
        RefreshTokenRecord first = record(new byte[32], NOW.minusDays(31),
                NOW.minusDays(1), true);
        when(repository.findByTokenHashForUpdate(Mockito.any(byte[].class)))
                .thenReturn(Optional.of(absoluteCurrent));
        when(repository.findAllBySessionIdOrderByCreatedAtAsc(Mockito.any(byte[].class)))
                .thenReturn(List.of(first, absoluteCurrent));
        assertFalse(service.refresh(token(4)).isPresent());
    }

    @Test
    void reuseReturnsRejectedOutcomeAndRequestsWholeSessionRevocation() {
        RefreshTokenRepository repository = Mockito.mock(RefreshTokenRepository.class);
        AuthService service = service(repository);
        RefreshTokenRecord reused = record(tokenHash(token(5)), NOW.minusDays(1),
                NOW.plusDays(29), true);
        reused.setUsedAt(NOW.minusHours(1));
        when(repository.findByTokenHashForUpdate(Mockito.any(byte[].class)))
                .thenReturn(Optional.of(reused));

        assertFalse(service.refresh(token(5)).isPresent());
        verify(repository).revokeAllBySessionId(
                Mockito.argThat(value -> java.util.Arrays.equals(value, SID)),
                Mockito.any(LocalDateTime.class), Mockito.eq("reuse"));
        verify(repository).markAllBySessionIdAsReuse(Mockito.any(byte[].class));
    }

    @Test
    void disabledPegawaiCannotRefreshAndSessionIsRevoked() {
        RefreshTokenRepository repository = Mockito.mock(RefreshTokenRepository.class);
        AuthService service = service(repository);
        RefreshTokenRecord record = record(tokenHash(token(6)), NOW.minusMinutes(1),
                NOW.plusDays(29), false);
        when(repository.findByTokenHashForUpdate(Mockito.any(byte[].class)))
                .thenReturn(Optional.of(record));
        when(repository.findAllBySessionIdOrderByCreatedAtAsc(Mockito.any(byte[].class)))
                .thenReturn(List.of(record));

        assertFalse(service.refresh(token(6)).isPresent());
        verify(repository).revokeAllBySessionId(
                Mockito.eq(SID), Mockito.any(LocalDateTime.class), Mockito.eq("pegawai_nonaktif"));
    }

    @Test
    void logoutIsIdempotentForSameValidAccessToken() {
        RefreshTokenRepository repository = Mockito.mock(RefreshTokenRepository.class);
        AuthService service = service(repository);
        byte[] secret = new byte[32];
        JwtTokenService jwt = new JwtTokenService(Base64.getEncoder().encodeToString(secret));
        String sid = Base64.getUrlEncoder().withoutPadding().encodeToString(SID);
        String accessToken = Jwts.builder()
                .subject("1").claim("idPegawai", 1).claim("role", "kasir").claim("sid", sid)
                .issuedAt(java.util.Date.from(java.time.Instant.now()))
                .expiration(java.util.Date.from(java.time.Instant.now().plusSeconds(900)))
                .issuer(JwtTokenService.ISSUER)
                .audience().add(JwtTokenService.AUDIENCE).and()
                .signWith(new SecretKeySpec(secret, "HmacSHA256"), Jwts.SIG.HS256).compact();
        AuthService logoutService = new AuthService(Mockito.mock(PegawaiRepository.class),
                repository, new Pbkdf2PasswordVerifier(), jwt);

        logoutService.logout(accessToken);
        logoutService.logout(accessToken);

        verify(repository, Mockito.times(2)).revokeAllBySessionId(
                Mockito.argThat(value -> java.util.Arrays.equals(value, SID)),
                Mockito.any(LocalDateTime.class), Mockito.eq("logout"));
    }

    @Test
    void logoutRejectsInvalidAccessToken() {
        RefreshTokenRepository repository = Mockito.mock(RefreshTokenRepository.class);
        AuthService logoutService = new AuthService(Mockito.mock(PegawaiRepository.class),
                repository, new Pbkdf2PasswordVerifier(),
                new JwtTokenService(Base64.getEncoder().encodeToString(new byte[32])));
        assertThrows(KredensialTidakValidException.class,
                () -> logoutService.logout("invalid"));
        Mockito.verifyNoInteractions(repository);
    }

    private AuthService service(RefreshTokenRepository repository) {
        return new AuthService(Mockito.mock(PegawaiRepository.class), repository,
                new Pbkdf2PasswordVerifier(),
                new JwtTokenService(Base64.getEncoder().encodeToString(new byte[32])));
    }

    private RefreshTokenRecord record(byte[] hash, LocalDateTime created,
            LocalDateTime expiry, boolean active) {
        Pegawai pegawai = new Pegawai();
        pegawai.setIdPegawai(1);
        pegawai.setNamaPegawai("Pegawai");
        pegawai.setPeran("kasir");
        pegawai.setAktif(active);
        RefreshTokenRecord record = new RefreshTokenRecord();
        record.setSessionId(SID.clone());
        record.setPegawai(pegawai);
        record.setTokenHash(hash);
        record.setCreatedAt(created);
        record.setExpiresAt(expiry);
        return record;
    }

    private String token(int seed) {
        byte[] bytes = new byte[32];
        bytes[0] = (byte) seed;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private byte[] tokenHash(String rawToken) {
        try {
            return java.security.MessageDigest.getInstance("SHA-256")
                    .digest(Base64.getUrlDecoder().decode(rawToken));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
