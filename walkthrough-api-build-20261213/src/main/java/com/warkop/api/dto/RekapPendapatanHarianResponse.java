package com.warkop.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RekapPendapatanHarianResponse(LocalDate tanggal, long jumlahTransaksi,
        BigDecimal totalPendapatan) { }
