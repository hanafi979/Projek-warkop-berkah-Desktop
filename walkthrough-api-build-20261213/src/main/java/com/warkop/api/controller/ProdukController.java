
package com.warkop.api.controller;

import com.warkop.api.dto.ProdukRequest;
import com.warkop.api.dto.ProdukResponse;
import com.warkop.api.service.ProdukService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/produk")
public class ProdukController {

    private final ProdukService produkService;

    public ProdukController(ProdukService produkService) {
        this.produkService = produkService;
    }

    // Menampilkan semua produk
    @GetMapping
    public ResponseEntity<List<ProdukResponse>> getAllProduk() {
        return ResponseEntity.ok(
                produkService.getAllProduk()
        );
    }

    // Menampilkan produk berdasarkan ID
    @GetMapping("/{id}")
    public ResponseEntity<ProdukResponse> getProdukById(
            @PathVariable Integer id) {

        return ResponseEntity.ok(
                produkService.getProdukById(id)
        );
    }

    // Mencari produk berdasarkan nama
    @GetMapping("/cari")
    public ResponseEntity<List<ProdukResponse>> cariProduk(
            @RequestParam String nama) {

        return ResponseEntity.ok(
                produkService.cariProduk(nama)
        );
    }

    // Menampilkan produk aktif
    @GetMapping("/aktif")
    public ResponseEntity<List<ProdukResponse>> getProdukAktif() {
        return ResponseEntity.ok(
                produkService.getProdukAktif()
        );
    }

    // Menampilkan produk berdasarkan kategori
    @GetMapping("/kategori/{idKategori}")
    public ResponseEntity<List<ProdukResponse>> getProdukByKategori(
            @PathVariable Integer idKategori) {

        return ResponseEntity.ok(
                produkService.getProdukByKategori(idKategori)
        );
    }

    // Menambahkan produk
    @PostMapping
    public ResponseEntity<ProdukResponse> tambahProduk(
            @RequestBody ProdukRequest request) {

        ProdukResponse hasil =
                produkService.tambahProduk(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(hasil);
    }

    // Memperbarui produk
    @PutMapping("/{id}")
    public ResponseEntity<ProdukResponse> updateProduk(
            @PathVariable Integer id,
            @RequestBody ProdukRequest request) {

        return ResponseEntity.ok(
                produkService.updateProduk(id, request)
        );
    }

    // Menghapus produk
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> hapusProduk(
            @PathVariable Integer id) {

        produkService.hapusProduk(id);

        return ResponseEntity.noContent().build();
    }
}
