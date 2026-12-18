
package com.warkop.api.controller;

import com.warkop.api.dto.KategoriRequest;
import com.warkop.api.dto.KategoriResponse;
import com.warkop.api.service.KategoriService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/kategori")
public class KategoriController {

    private final KategoriService kategoriService;

    public KategoriController(KategoriService kategoriService) {
        this.kategoriService = kategoriService;
    }

    // Menampilkan semua kategori
    @GetMapping
    public ResponseEntity<List<KategoriResponse>> getAllKategori() {
        return ResponseEntity.ok(kategoriService.getAllKategori());
    }

    // Menampilkan kategori berdasarkan ID
    @GetMapping("/{id}")
    public ResponseEntity<KategoriResponse> getKategoriById(@PathVariable Integer id) {
        return kategoriService.getKategoriById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // Menambahkan kategori baru
    @PostMapping
    public ResponseEntity<KategoriResponse> tambahKategori(
            @RequestBody(required = false) KategoriRequest request) {
        KategoriResponse hasil = kategoriService.tambahKategori(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(hasil);
    }

    // Memperbarui kategori
    @PutMapping("/{id}")
    public ResponseEntity<KategoriResponse> updateKategori(
            @PathVariable Integer id,
            @RequestBody(required = false) KategoriRequest request) {

        return ResponseEntity.ok(kategoriService.updateKategori(id, request));
    }

    // Menghapus kategori
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> hapusKategori(@PathVariable Integer id) {
        kategoriService.hapusKategori(id);
        return ResponseEntity.noContent().build();
    }
}
