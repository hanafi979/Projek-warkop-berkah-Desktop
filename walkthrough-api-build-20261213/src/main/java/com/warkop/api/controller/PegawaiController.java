
package com.warkop.api.controller;

import com.warkop.api.dto.PegawaiRequest;
import com.warkop.api.dto.PegawaiResponse;
import com.warkop.api.service.PegawaiService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pegawai")
public class PegawaiController {

    private final PegawaiService pegawaiService;

    public PegawaiController(PegawaiService pegawaiService) {
        this.pegawaiService = pegawaiService;
    }

    // Menampilkan semua pegawai
    @GetMapping
    public ResponseEntity<List<PegawaiResponse>> getAllPegawai() {
        return ResponseEntity.ok(
                pegawaiService.getAllPegawai()
        );
    }

    // Menampilkan pegawai berdasarkan ID
    @GetMapping("/{id}")
    public ResponseEntity<PegawaiResponse> getPegawaiById(
            @PathVariable Integer id) {

        return ResponseEntity.ok(
                pegawaiService.getPegawaiById(id)
        );
    }

    // Menampilkan pegawai aktif
    @GetMapping("/aktif")
    public ResponseEntity<List<PegawaiResponse>> getPegawaiAktif() {
        return ResponseEntity.ok(
                pegawaiService.getPegawaiAktif()
        );
    }

    // Menampilkan pegawai berdasarkan peran
    @GetMapping("/peran/{peran}")
    public ResponseEntity<List<PegawaiResponse>> getPegawaiByPeran(
            @PathVariable String peran) {

        return ResponseEntity.ok(
                pegawaiService.getPegawaiByPeran(peran)
        );
    }

    // Menambahkan pegawai
    @PostMapping
    public ResponseEntity<PegawaiResponse> tambahPegawai(
            @RequestBody(required = false) PegawaiRequest request) {

        PegawaiResponse hasil =
                pegawaiService.tambahPegawai(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(hasil);
    }

    // Memperbarui pegawai
    @PutMapping("/{id}")
    public ResponseEntity<PegawaiResponse> updatePegawai(
            @PathVariable Integer id,
            @RequestBody(required = false) PegawaiRequest request) {

        return ResponseEntity.ok(
                pegawaiService.updatePegawai(id, request)
        );
    }

    // Menghapus pegawai
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> hapusPegawai(
            @PathVariable Integer id) {

        pegawaiService.hapusPegawai(id);

        return ResponseEntity.noContent().build();
    }
}
