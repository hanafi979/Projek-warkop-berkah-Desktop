
package com.warkop.api.service;

import com.warkop.api.dto.KategoriRequest;
import com.warkop.api.dto.KategoriResponse;
import com.warkop.api.entity.Kategori;
import com.warkop.api.exception.NamaKategoriDuplikatException;
import com.warkop.api.repository.KategoriRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class KategoriService {

    private final KategoriRepository kategoriRepository;

    public KategoriService(KategoriRepository kategoriRepository) {
        this.kategoriRepository = kategoriRepository;
    }

    // Mengambil semua kategori
    public List<KategoriResponse> getAllKategori() {
        return kategoriRepository.findAll().stream()
                .map(this::ubahKeResponse)
                .toList();
    }

    // Mengambil kategori berdasarkan ID
    public Optional<KategoriResponse> getKategoriById(Integer id) {
        return kategoriRepository.findById(id)
                .map(this::ubahKeResponse);
    }

    // Menambahkan kategori baru
    public KategoriResponse tambahKategori(KategoriRequest request) {
        String namaKategori = validasiDanNormalisasi(request);

        if (kategoriRepository.existsByNamaKategori(namaKategori)) {
            throw new NamaKategoriDuplikatException();
        }

        Kategori kategori = new Kategori();
        kategori.setNamaKategori(namaKategori);
        kategori.setDeskripsi(request.getDeskripsi());

        return ubahKeResponse(kategoriRepository.save(kategori));
    }

    // Memperbarui kategori
    public KategoriResponse updateKategori(Integer id, KategoriRequest request) {
        String namaKategori = validasiDanNormalisasi(request);
        Kategori kategoriLama = kategoriRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Kategori tidak ditemukan."));

        if (kategoriRepository.existsByNamaKategori(namaKategori)
                && !kategoriLama.getNamaKategori().equals(namaKategori)) {
            throw new NamaKategoriDuplikatException();
        }

        kategoriLama.setNamaKategori(namaKategori);
        kategoriLama.setDeskripsi(request.getDeskripsi());

        return ubahKeResponse(kategoriRepository.save(kategoriLama));
    }

    // Menghapus kategori
    public void hapusKategori(Integer id) {
        Kategori kategori = kategoriRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Kategori tidak ditemukan."));

        kategoriRepository.delete(kategori);
    }

    private String validasiDanNormalisasi(KategoriRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Data kategori wajib diisi.");
        }

        String namaKategori = request.getNamaKategori();
        if (namaKategori == null || namaKategori.trim().isEmpty()) {
            throw new IllegalArgumentException("Nama kategori wajib diisi.");
        }

        namaKategori = namaKategori.trim();
        if (namaKategori.length() > 100) {
            throw new IllegalArgumentException(
                    "Nama kategori maksimal 100 karakter.");
        }

        if (request.getDeskripsi() != null
                && request.getDeskripsi().length() > 255) {
            throw new IllegalArgumentException(
                    "Deskripsi kategori maksimal 255 karakter.");
        }

        return namaKategori;
    }

    private KategoriResponse ubahKeResponse(Kategori kategori) {
        return new KategoriResponse(
                kategori.getIdKategori(),
                kategori.getNamaKategori(),
                kategori.getDeskripsi());
    }
}
