package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.warkop.api.dto.PegawaiRequest;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.RefreshTokenRepository;
import java.security.GeneralSecurityException;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import java.util.regex.Pattern;

class Pbkdf2PasswordVerifierTest {

    private static final String PASSWORD = "Password existing 123!";
    private final Pbkdf2PasswordVerifier verifier = new Pbkdf2PasswordVerifier();

    @Test
    void verifiesCorrectAndIncorrectPasswordAgainstExistingFormat() throws Exception {
        String storedHash = existingFormatHash(PASSWORD, new byte[16]);

        assertTrue(verifier.verify(PASSWORD, storedHash));
        assertFalse(verifier.verify("password yang salah", storedHash));
    }

    @Test
    void rejectsMalformedUnknownOrUnsupportedHashes() throws Exception {
        String validHash = existingFormatHash(PASSWORD, new byte[16]);
        String validSalt = Base64.getEncoder().encodeToString(new byte[16]);
        String validKey = Base64.getEncoder().encodeToString(new byte[32]);

        assertFalse(verifier.verify(PASSWORD, "rusak"));
        assertFalse(verifier.verify(PASSWORD, "pbkdf2$210000$%%$" + validKey));
        assertFalse(verifier.verify(PASSWORD, "pbkdf2$210000$" +
                Base64.getEncoder().encodeToString(new byte[15]) + "$" + validKey));
        assertFalse(verifier.verify(PASSWORD, "pbkdf2$210000$" + validSalt + "$" +
                Base64.getEncoder().encodeToString(new byte[31])));
        assertFalse(verifier.verify(PASSWORD, validHash.replace("pbkdf2$", "other$")));
        assertFalse(verifier.verify(PASSWORD, validHash.replace("$210000$", "$210001$")));
    }

    @Test
    void rejectsNullAndTooLongPassword() throws Exception {
        String storedHash = existingFormatHash(PASSWORD, new byte[16]);

        assertFalse(verifier.verify(null, storedHash));
        assertFalse(verifier.verify("x".repeat(
                Pbkdf2PasswordVerifier.MAX_PASSWORD_LENGTH + 1), storedHash));
    }

    @Test
    void pegawaiServiceKeepsExistingHashFormatAndRejectsTooLongPassword() {
        PegawaiRepository repository = Mockito.mock(PegawaiRepository.class);
        when(repository.existsByUsername("kasir1")).thenReturn(false);
        when(repository.save(any(Pegawai.class))).thenAnswer(invocation -> invocation.getArgument(0));
        PegawaiService service = new PegawaiService(repository,
                Mockito.mock(RefreshTokenRepository.class));

        PegawaiRequest request = new PegawaiRequest();
        request.setNamaPegawai("Kasir Satu");
        request.setUsername("kasir1");
        request.setPassword(PASSWORD);
        request.setPeran("kasir");
        request.setAktif(true);

        service.tambahPegawai(request);

        ArgumentCaptor<Pegawai> captor = ArgumentCaptor.forClass(Pegawai.class);
        verify(repository).save(captor.capture());
        String generatedHash = captor.getValue().getPasswordHash();
        assertTrue(Pattern.matches(
                "^pbkdf2\\$210000\\$[A-Za-z0-9+/]{22}==\\$[A-Za-z0-9+/]{43}=$",
                generatedHash));
        assertTrue(verifier.verify(PASSWORD, generatedHash));

        request.setPassword("x".repeat(Pbkdf2PasswordVerifier.MAX_PASSWORD_LENGTH + 1));
        Executable action = () -> service.tambahPegawai(request);
        assertThrows(IllegalArgumentException.class, action);
    }

    private String existingFormatHash(String password, byte[] salt)
            throws GeneralSecurityException {
        javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(
                password.toCharArray(), salt, 210000, 256);
        try {
            byte[] key = javax.crypto.SecretKeyFactory
                    .getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            return "pbkdf2$210000$"
                    + Base64.getEncoder().encodeToString(salt) + "$"
                    + Base64.getEncoder().encodeToString(key);
        } finally {
            spec.clearPassword();
        }
    }
}
