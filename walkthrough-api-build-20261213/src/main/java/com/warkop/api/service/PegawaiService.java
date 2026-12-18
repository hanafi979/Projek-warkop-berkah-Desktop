
package com.warkop.api.service;

import com.warkop.api.dto.PegawaiRequest;
import com.warkop.api.dto.PegawaiResponse;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.exception.UsernameDuplikatException;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.RefreshTokenRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
public class PegawaiService {

    private final PegawaiRepository pegawaiRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    private static final int ITERATIONS = 210000;
    private static final int KEY_LENGTH = 256;
    private static final int SALT_LENGTH = 16;

    public PegawaiService(PegawaiRepository pegawaiRepository,
            RefreshTokenRepository refreshTokenRepository) {
        this.pegawaiRepository = pegawaiRepository;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    // Menampilkan semua pegawai
    public List<PegawaiResponse> getAllPegawai() {
        return pegawaiRepository.findAll()
                .stream()
                .map(this::ubahKeResponse)
                .toList();
    }

    // Menampilkan pegawai berdasarkan ID
    public PegawaiResponse getPegawaiById(Integer id) {
        return ubahKeResponse(cariPegawai(id));
    }

    // Mencari pegawai berdasarkan username
    public PegawaiResponse getPegawaiByUsername(String username) {
        Pegawai pegawai = pegawaiRepository.findByUsername(username)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Username tidak ditemukan."
                        ));

        return ubahKeResponse(pegawai);
    }

    // Menampilkan pegawai aktif
    public List<PegawaiResponse> getPegawaiAktif() {
        return pegawaiRepository.findByAktifTrue()
                .stream()
                .map(this::ubahKeResponse)
                .toList();
    }

    // Menampilkan pegawai berdasarkan peran
    public List<PegawaiResponse> getPegawaiByPeran(String peran) {
        validasiPeran(peran);

        return pegawaiRepository.findByPeran(peran.toLowerCase())
                .stream()
                .map(this::ubahKeResponse)
                .toList();
    }

    // Menambahkan pegawai
    @Transactional
    public PegawaiResponse tambahPegawai(PegawaiRequest request) {
        validasiPegawai(request, true);

        if (pegawaiRepository.existsByUsername(request.getUsername())) {
            throw new UsernameDuplikatException();
        }

        Pegawai pegawai = new Pegawai();

        pegawai.setNamaPegawai(request.getNamaPegawai().trim());
        pegawai.setUsername(request.getUsername().trim());
        pegawai.setPasswordHash(hashPassword(request.getPassword()));
        pegawai.setPeran(request.getPeran().toLowerCase());
        pegawai.setTelepon(request.getTelepon());
        pegawai.setAktif(request.getAktif());

        Pegawai hasil = pegawaiRepository.save(pegawai);

        return ubahKeResponse(hasil);
    }

    // Memperbarui pegawai
    @Transactional
    public PegawaiResponse updatePegawai(
            Integer id, PegawaiRequest request) {

        validasiPegawai(request, false);

        Pegawai pegawaiLama = cariPegawai(id);

        String usernameBaru = request.getUsername().trim();

        if (pegawaiRepository.existsByUsername(usernameBaru)
                && !pegawaiLama.getUsername().equals(usernameBaru)) {
            throw new UsernameDuplikatException();
        }

        String peranBaru = request.getPeran().toLowerCase(Locale.ROOT);
        boolean passwordBerubah = request.getPassword() != null
                && !request.getPassword().isBlank();
        boolean peranBerubah = pegawaiLama.getPeran() == null
                || !pegawaiLama.getPeran().equalsIgnoreCase(peranBaru);
        boolean statusBerubah = !Objects.equals(
                pegawaiLama.getAktif(), request.getAktif());

        if (passwordBerubah || peranBerubah || statusBerubah) {
            refreshTokenRepository.revokeAllByPegawaiId(
                    id, waktuUtc(), "akun_diubah");
            // The bulk repository method clears the persistence context.
            // Reload so subsequent mutations and save use a managed fresh entity.
            pegawaiLama = cariPegawai(id);
        }

        pegawaiLama.setNamaPegawai(request.getNamaPegawai().trim());
        pegawaiLama.setUsername(usernameBaru);
        pegawaiLama.setPeran(peranBaru);
        pegawaiLama.setTelepon(request.getTelepon());
        pegawaiLama.setAktif(request.getAktif());

        // Password hanya diubah jika pengguna mengisi password baru
        if (request.getPassword() != null
                && !request.getPassword().isBlank()) {

            pegawaiLama.setPasswordHash(
                    hashPassword(request.getPassword())
            );
        }

        Pegawai hasil = pegawaiRepository.save(pegawaiLama);

        return ubahKeResponse(hasil);
    }

    // Menghapus pegawai
    @Transactional
    public void hapusPegawai(Integer id) {
        cariPegawai(id);
        refreshTokenRepository.revokeAllByPegawaiId(
                id, waktuUtc(), "pegawai_dihapus");
        // revokeAllByPegawaiId clears the persistence context.
        Pegawai pegawai = cariPegawai(id);
        pegawaiRepository.delete(pegawai);
    }

    private LocalDateTime waktuUtc() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    // Mencari data pegawai dari database
    private Pegawai cariPegawai(Integer id) {
        return pegawaiRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Pegawai tidak ditemukan."
                        ));
    }

    // Mengubah entity menjadi response DTO
    private PegawaiResponse ubahKeResponse(Pegawai pegawai) {
        return new PegawaiResponse(
                pegawai.getIdPegawai(),
                pegawai.getNamaPegawai(),
                pegawai.getUsername(),
                pegawai.getPeran(),
                pegawai.getTelepon(),
                pegawai.getAktif(),
                pegawai.getDibuatPada()
        );
    }

    // Melakukan hashing password menggunakan PBKDF2
    private String hashPassword(String password) {
        byte[] salt = new byte[SALT_LENGTH];
        secureRandom.nextBytes(salt);

        PBEKeySpec spec = new PBEKeySpec(
                password.toCharArray(),
                salt,
                ITERATIONS,
                KEY_LENGTH
        );

        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(
                    "PBKDF2WithHmacSHA256"
            );

            byte[] hash = factory.generateSecret(spec).getEncoded();

            return "pbkdf2$" + ITERATIONS + "$"
                    + Base64.getEncoder().encodeToString(salt) + "$"
                    + Base64.getEncoder().encodeToString(hash);

        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(
                    "Gagal melakukan hashing password.", e
            );
        } finally {
            spec.clearPassword();
        }
    }

    // Validasi data pegawai
    private void validasiPegawai(
            PegawaiRequest request, boolean passwordWajib) {

        if (request == null) {
            throw new IllegalArgumentException("Data pegawai wajib diisi.");
        }

        if (request.getNamaPegawai() == null
                || request.getNamaPegawai().isBlank()) {
            throw new IllegalArgumentException(
                    "Nama pegawai wajib diisi."
            );
        }

        String namaPegawai = request.getNamaPegawai().trim();
        if (namaPegawai.length() > 100) {
            throw new IllegalArgumentException(
                    "Nama pegawai maksimal 100 karakter."
            );
        }
        request.setNamaPegawai(namaPegawai);

        if (request.getUsername() == null
                || request.getUsername().isBlank()) {
            throw new IllegalArgumentException(
                    "Username wajib diisi."
            );
        }

        String username = request.getUsername().trim();
        if (username.length() > 50) {
            throw new IllegalArgumentException(
                    "Username maksimal 50 karakter."
            );
        }
        request.setUsername(username);

        if (request.getTelepon() != null) {
            String telepon = request.getTelepon().trim();
            if (telepon.isEmpty()) {
                request.setTelepon(null);
            } else if (telepon.length() > 20) {
                throw new IllegalArgumentException(
                        "Telepon maksimal 20 karakter."
                );
            } else {
                request.setTelepon(telepon);
            }
        }

        if (passwordWajib && (request.getPassword() == null
                || request.getPassword().isBlank())) {
            throw new IllegalArgumentException(
                    "Password wajib diisi."
            );
        }

        if (request.getPassword() != null
                && request.getPassword().length()
                > Pbkdf2PasswordVerifier.MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "Password maksimal "
                            + Pbkdf2PasswordVerifier.MAX_PASSWORD_LENGTH
                            + " karakter."
            );
        }

        if (request.getAktif() == null) {
            throw new IllegalArgumentException(
                    "Status aktif wajib diisi."
            );
        }

        validasiPeran(request.getPeran());
    }

    // Validasi peran pegawai
    private void validasiPeran(String peran) {
        if (peran == null
                || (!peran.equalsIgnoreCase("admin")
                && !peran.equalsIgnoreCase("kasir"))) {
            throw new IllegalArgumentException(
                    "Peran hanya boleh admin atau kasir."
            );
        }
    }
}
