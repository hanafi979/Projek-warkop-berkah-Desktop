package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.warkop.api.dto.LoginRequest;
import com.warkop.api.dto.LoginResponse;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.RefreshTokenRecord;
import com.warkop.api.exception.KredensialTidakValidException;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.RefreshTokenRepository;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

class AuthServiceTest {

    private static final String PASSWORD = "pegawai-secret";

    @Test
    void loginStoresOnlyRefreshHashAndCreatesThirtyDaySession() throws Exception {
        PegawaiRepository pegawaiRepository = Mockito.mock(PegawaiRepository.class);
        RefreshTokenRepository refreshRepository = Mockito.mock(RefreshTokenRepository.class);
        Pbkdf2PasswordVerifier verifier = new Pbkdf2PasswordVerifier();
        JwtTokenService jwt = new JwtTokenService(
                Base64.getEncoder().encodeToString(new byte[32]));
        Pegawai pegawai = activePegawai();
        when(pegawaiRepository.findByUsername("kasir1")).thenReturn(Optional.of(pegawai));

        AuthService service = new AuthService(pegawaiRepository, refreshRepository, verifier, jwt);
        LoginResponse response = service.login(new LoginRequest(" kasir1 ", PASSWORD));

        ArgumentCaptor<RefreshTokenRecord> captor =
                ArgumentCaptor.forClass(RefreshTokenRecord.class);
        verify(refreshRepository).save(captor.capture());
        RefreshTokenRecord saved = captor.getValue();
        byte[] rawToken = Base64.getUrlDecoder().decode(response.getRefreshToken());
        byte[] expectedHash = MessageDigest.getInstance("SHA-256").digest(rawToken);

        assertEquals(32, rawToken.length);
        assertEquals(16, saved.getSessionId().length);
        assertTrue(MessageDigest.isEqual(expectedHash, saved.getTokenHash()));
        assertNotEquals(response.getRefreshToken(),
                Base64.getEncoder().encodeToString(saved.getTokenHash()));
        assertEquals(30L * 24 * 60 * 60,
                java.time.Duration.between(saved.getCreatedAt(), saved.getExpiresAt()).toSeconds());
        assertEquals(900, response.getExpiresIn());
        assertEquals(4, response.getIdPegawai());
        assertEquals("Pegawai Satu", response.getNamaPegawai());
        assertEquals("kasir", response.getPeran());
        assertEquals("4", jwt.validateAccessToken(response.getAccessToken()).getSubject());
    }

    @Test
    void wrongPasswordUnknownUsernameAndInactiveAccountHaveSameGenericError() throws Exception {
        PegawaiRepository pegawaiRepository = Mockito.mock(PegawaiRepository.class);
        RefreshTokenRepository refreshRepository = Mockito.mock(RefreshTokenRepository.class);
        Pegawai active = activePegawai();
        Pegawai inactive = activePegawai();
        inactive.setAktif(false);
        when(pegawaiRepository.findByUsername("kasir1"))
                .thenReturn(Optional.of(active), Optional.of(inactive));
        when(pegawaiRepository.findByUsername("missing")).thenReturn(Optional.empty());
        AuthService service = new AuthService(pegawaiRepository, refreshRepository,
                new Pbkdf2PasswordVerifier(), new JwtTokenService(
                        Base64.getEncoder().encodeToString(new byte[32])));

        KredensialTidakValidException wrongPassword = assertThrows(
                KredensialTidakValidException.class,
                () -> service.login(new LoginRequest("kasir1", "wrong")));
        KredensialTidakValidException unknown = assertThrows(
                KredensialTidakValidException.class,
                () -> service.login(new LoginRequest("missing", PASSWORD)));
        KredensialTidakValidException disabled = assertThrows(
                KredensialTidakValidException.class,
                () -> service.login(new LoginRequest("kasir1", PASSWORD)));

        assertEquals(wrongPassword.getMessage(), unknown.getMessage());
        assertEquals(wrongPassword.getMessage(), disabled.getMessage());
        Mockito.verifyNoInteractions(refreshRepository);
    }

    private Pegawai activePegawai() throws Exception {
        Pegawai pegawai = new Pegawai();
        pegawai.setIdPegawai(4);
        pegawai.setNamaPegawai("Pegawai Satu");
        pegawai.setUsername("kasir1");
        pegawai.setPeran("kasir");
        pegawai.setAktif(true);
        pegawai.setPasswordHash(hash(PASSWORD));
        return pegawai;
    }

    private String hash(String password) throws Exception {
        byte[] salt = new byte[16];
        javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(
                password.toCharArray(), salt, 210000, 256);
        try {
            byte[] key = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            return "pbkdf2$210000$" + Base64.getEncoder().encodeToString(salt)
                    + "$" + Base64.getEncoder().encodeToString(key);
        } finally {
            spec.clearPassword();
        }
    }
}
