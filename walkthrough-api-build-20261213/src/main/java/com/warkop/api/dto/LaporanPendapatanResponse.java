package com.warkop.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record LaporanPendapatanResponse(String periode, LocalDate tanggal, Integer bulan, Integer tahun,
        long jumlahTransaksi, BigDecimal totalPendapatan, BigDecimal totalTunai, BigDecimal totalQris,
        BigDecimal rataRataTransaksi, List<RekapPendapatanHarianResponse> rekapHarian) { }
