package com.warkop.api.controller;

import com.warkop.api.dto.LaporanPendapatanResponse;
import com.warkop.api.service.LaporanPendapatanService;
import java.time.DateTimeException;
import java.time.LocalDate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/laporan/pendapatan")
public class LaporanPendapatanController {
    private final LaporanPendapatanService service;
    public LaporanPendapatanController(LaporanPendapatanService service) { this.service = service; }

    @GetMapping("/harian")
    public ResponseEntity<LaporanPendapatanResponse> harian(@RequestParam String tanggal) {
        try { return ResponseEntity.ok(service.harian(LocalDate.parse(tanggal))); }
        catch (DateTimeException | NullPointerException ex) {
            throw new IllegalArgumentException("tanggal wajib berformat yyyy-MM-dd.");
        }
    }

    @GetMapping("/bulanan")
    public ResponseEntity<LaporanPendapatanResponse> bulanan(
            @RequestParam int bulan, @RequestParam int tahun) {
        try { return ResponseEntity.ok(service.bulanan(bulan, tahun)); }
        catch (DateTimeException ex) {
            throw new IllegalArgumentException("bulan harus 1–12 dan tahun harus valid.");
        }
    }
}
