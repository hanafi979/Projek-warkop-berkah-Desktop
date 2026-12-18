
package com.warkop.api.service;

import com.warkop.api.dto.ProdukRequest;
import com.warkop.api.dto.ProdukResponse;
import com.warkop.api.entity.Kategori;
import com.warkop.api.entity.Produk;
import com.warkop.api.repository.KategoriRepository;
import com.warkop.api.repository.ProdukRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@Transactional
public class ProdukService {

    private final ProdukRepository produkRepository;
    private final KategoriRepository kategoriRepository;

    public ProdukService(
            ProdukRepository produkRepository,
            KategoriRepository kategoriRepository) {

        this.produkRepository = produkRepository;
        this.kategoriRepository = kategoriRepository;
    }

    // Mengambil semua produk
    public List<ProdukResponse> getAllProduk() {
        return produkRepository.findAll()
                .stream()
                .map(this::ubahKeResponse)
                .toList();
    }

    // Mengambil produk berdasarkan ID
    public ProdukResponse getProdukById(Integer id) {
        return ubahKeResponse(cariProduk(id));
    }

    // Mencari produk berdasarkan nama
    public List<ProdukResponse> cariProduk(String nama) {
        if (nama == null || nama.isBlank()) {
            throw new IllegalArgumentException(
                    "Nama produk untuk pencarian wajib diisi."
            );
        }

        return produkRepository
                .findByNamaProdukContainingIgnoreCase(nama.trim())
                .stream()
                .map(this::ubahKeResponse)
                .toList();
    }

    // Mengambil produk yang aktif
    public List<ProdukResponse> getProdukAktif() {
        return produkRepository.findByAktifTrue()
                .stream()
                .map(this::ubahKeResponse)
                .toList();
    }

    // Mengambil produk berdasarkan kategori
    public List<ProdukResponse> getProdukByKategori(
            Integer idKategori) {

        if (idKategori == null) {
            throw new IllegalArgumentException(
                    "ID kategori wajib diisi."
            );
        }

        if (!kategoriRepository.existsById(idKategori)) {
            throw new IllegalArgumentException(
                    "Kategori tidak ditemukan."
            );
        }

        return produkRepository.findByKategoriIdKategori(idKategori)
                .stream()
                .map(this::ubahKeResponse)
                .toList();
    }

    // Menambahkan produk
    public ProdukResponse tambahProduk(ProdukRequest request) {
        validasiProduk(request);

        Kategori kategori = cariKategori(request.getIdKategori());

        Produk produk = new Produk();

        produk.setKategori(kategori);
        produk.setNamaProduk(request.getNamaProduk());
        produk.setHarga(request.getHarga());
        produk.setStok(request.getStok());
        produk.setAktif(request.getAktif());

        Produk hasil = produkRepository.save(produk);

        return ubahKeResponse(hasil);
    }

    // Memperbarui produk
    public ProdukResponse updateProduk(
            Integer id, ProdukRequest request) {

        validasiProduk(request);

        // Gunakan lock yang sama seperti checkout agar pembacaan dan penulisan
        // produk terserialisasi terhadap perubahan stok penjualan.
        Produk produkLama = produkRepository.cariProdukDenganLock(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Produk tidak ditemukan."));
        Kategori kategori = cariKategori(request.getIdKategori());

        produkLama.setKategori(kategori);
        produkLama.setNamaProduk(request.getNamaProduk());
        produkLama.setHarga(request.getHarga());
        produkLama.setStok(request.getStok());
        produkLama.setAktif(request.getAktif());

        Produk hasil = produkRepository.save(produkLama);

        return ubahKeResponse(hasil);
    }

    // Menghapus produk
    public void hapusProduk(Integer id) {
        Produk produk = cariProduk(id);
        produkRepository.delete(produk);
    }

    // Mencari produk berdasarkan ID
    private Produk cariProduk(Integer id) {
        return produkRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Produk tidak ditemukan."
                        ));
    }

    // Mencari kategori berdasarkan ID
    private Kategori cariKategori(Integer idKategori) {
        return kategoriRepository.findById(idKategori)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Kategori tidak ditemukan."
                        ));
    }

    // Mengubah entity menjadi response DTO
    private ProdukResponse ubahKeResponse(Produk produk) {
        return new ProdukResponse(
                produk.getIdProduk(),
                produk.getKategori().getIdKategori(),
                produk.getKategori().getNamaKategori(),
                produk.getNamaProduk(),
                produk.getHarga(),
                produk.getStok(),
                produk.getAktif()
        );
    }

    // Validasi data produk
    private void validasiProduk(ProdukRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Data produk wajib diisi."
            );
        }

        if (request.getNamaProduk() == null) {
            throw new IllegalArgumentException(
                    "Nama produk wajib diisi."
            );
        }

        String namaProduk = request.getNamaProduk().trim();
        if (namaProduk.isBlank()) {
            throw new IllegalArgumentException(
                    "Nama produk wajib diisi."
            );
        }

        if (namaProduk.length() > 120) {
            throw new IllegalArgumentException(
                    "Nama produk maksimal 120 karakter."
            );
        }
        request.setNamaProduk(namaProduk);

        if (request.getHarga() == null
                || request.getHarga().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Harga harus lebih dari 0."
            );
        }

        BigDecimal harga = request.getHarga();
        int digitSebelumDesimal = harga.precision() - harga.scale();
        if (harga.scale() > 2 || digitSebelumDesimal > 10) {
            throw new IllegalArgumentException(
                    "Harga maksimal 10 digit sebelum desimal dan 2 digit setelah desimal."
            );
        }

        if (request.getStok() == null
                || request.getStok() < 0) {
            throw new IllegalArgumentException(
                    "Stok tidak boleh negatif."
            );
        }

        if (request.getAktif() == null) {
            throw new IllegalArgumentException(
                    "Status aktif wajib diisi."
            );
        }

        if (request.getIdKategori() == null) {
            throw new IllegalArgumentException(
                    "Kategori wajib dipilih."
            );
        }
    }
}
