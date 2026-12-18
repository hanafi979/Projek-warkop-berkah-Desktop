
package com.warkop.api.controller;

import com.warkop.api.dto.PenjualanRequest;
import com.warkop.api.dto.PenjualanResponse;
import com.warkop.api.dto.MetodePembayaranRequest;
import com.warkop.api.service.PenjualanService;
import com.warkop.api.security.ApiPrincipal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import java.util.List;

@RestController
@RequestMapping("/api/penjualan")

public class PenjualanController {

    private final PenjualanService penjualanService;

    public PenjualanController(PenjualanService penjualanService) {
        this.penjualanService = penjualanService;
    }

    @GetMapping
    public ResponseEntity<List<PenjualanResponse>> getAllPenjualan() {
        return ResponseEntity.ok(penjualanService.getAllPenjualan());
    }

    @GetMapping("/{id}")
    public ResponseEntity<PenjualanResponse> getPenjualanById(
            @PathVariable Long id) {
        return ResponseEntity.ok(penjualanService.getPenjualanById(id));
    }

    @GetMapping("/menunggu-pembayaran")
    public ResponseEntity<List<PenjualanResponse>> getPesananMenungguPembayaran() {
        return ResponseEntity.ok(penjualanService.getPesananMenungguPembayaran());
    }

    @PostMapping
    public ResponseEntity<PenjualanResponse> tambahPenjualan(
            @RequestBody PenjualanRequest request,
            @AuthenticationPrincipal ApiPrincipal principal) {

        PenjualanResponse penjualan =
                penjualanService.tambahPenjualan(request, principal.idPegawai());

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(penjualan);
    }

    @PostMapping("/tertunda")
    public ResponseEntity<PenjualanResponse> buatPesananMenungguPembayaran(
            @RequestBody PenjualanRequest request,
            @AuthenticationPrincipal ApiPrincipal principal) {
        PenjualanResponse response = penjualanService
                .buatPesananMenungguPembayaran(request, principal.idPegawai());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/{id}/pembayaran")
    public ResponseEntity<PenjualanResponse> konfirmasiPembayaran(
            @PathVariable Long id,
            @RequestBody MetodePembayaranRequest request,
            @AuthenticationPrincipal ApiPrincipal principal) {
        PenjualanResponse response = penjualanService.konfirmasiPembayaran(
                id, request == null ? null : request.getMetode(), principal.idPegawai());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/pembatalan")
    public ResponseEntity<PenjualanResponse> batalkanPesanan(
            @PathVariable Long id,
            @AuthenticationPrincipal ApiPrincipal principal) {
        return ResponseEntity.ok(penjualanService
                .batalkanPesananMenungguPembayaran(id, principal.idPegawai()));
    }
}
