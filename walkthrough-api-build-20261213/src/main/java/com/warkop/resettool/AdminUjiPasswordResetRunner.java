package com.warkop.resettool;

import com.warkop.api.dto.PegawaiRequest;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.service.PegawaiService;
import com.warkop.api.service.Pbkdf2PasswordVerifier;
import java.io.Console;
import java.util.Arrays;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * One-off, opt-in password reset for the specifically designated test admin.
 * Run only from an interactive terminal with the explicit enable property.
 */
@Component
@ConditionalOnProperty(name = "app.admin-uji-password-reset.enabled", havingValue = "true")
public class AdminUjiPasswordResetRunner implements ApplicationRunner {

    private static final int TARGET_ID = 63;
    private static final String TARGET_USERNAME = "admin_uji";

    private final PegawaiRepository pegawaiRepository;
    private final PegawaiService pegawaiService;

    public AdminUjiPasswordResetRunner(
            PegawaiRepository pegawaiRepository,
            PegawaiService pegawaiService) {
        this.pegawaiRepository = pegawaiRepository;
        this.pegawaiService = pegawaiService;
    }

    @Override
    public void run(ApplicationArguments args) {
        Console console = System.console();
        if (console == null) {
            throw new IllegalStateException(
                    "Reset password memerlukan console interaktif; tidak ada perubahan dilakukan.");
        }

        Pegawai target = pegawaiRepository.findById(TARGET_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "Akun target ID 63 tidak ditemukan; tidak ada perubahan dilakukan."));
        if (target.getIdPegawai() != TARGET_ID
                || !TARGET_USERNAME.equals(target.getUsername())) {
            throw new IllegalStateException(
                    "Akun ID 63 bukan admin_uji; tidak ada perubahan dilakukan.");
        }

        console.printf("Reset password untuk %s (ID %d).%n", TARGET_USERNAME, TARGET_ID);
        char[] password = null;
        char[] confirmation = null;
        PegawaiRequest request = null;
        try {
            password = console.readPassword("Password baru: ");
            confirmation = console.readPassword("Ulangi password baru: ");
            if (password == null || confirmation == null) {
                throw new IllegalStateException("Input password dibatalkan; tidak ada perubahan dilakukan.");
            }
            if (password.length == 0) {
                throw new IllegalArgumentException("Password tidak boleh kosong.");
            }
            if (password.length > Pbkdf2PasswordVerifier.MAX_PASSWORD_LENGTH) {
                throw new IllegalArgumentException("Password melebihi batas panjang yang didukung.");
            }
            if (!Arrays.equals(password, confirmation)) {
                throw new IllegalArgumentException("Konfirmasi password tidak cocok.");
            }

            request = new PegawaiRequest();
            request.setNamaPegawai(target.getNamaPegawai());
            request.setUsername(TARGET_USERNAME);
            request.setPassword(new String(password));
            request.setPeran(target.getPeran());
            request.setTelepon(target.getTelepon());
            request.setAktif(target.getAktif());

            // Reuses the existing PBKDF2 hashing and transactional session-revocation path.
            pegawaiService.updatePegawai(TARGET_ID, request);
            console.printf("Password akun %s (ID %d) berhasil diubah.%n", TARGET_USERNAME, TARGET_ID);
        } finally {
            if (request != null) {
                request.setPassword(null);
            }
            if (password != null) Arrays.fill(password, '\0');
            if (confirmation != null) Arrays.fill(confirmation, '\0');
        }
    }
}
