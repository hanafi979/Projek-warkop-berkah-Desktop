package com.warkop.api.repository;

import java.math.BigDecimal;

public interface LaporanPendapatanMetrics {
    Long getJumlahTransaksi();
    BigDecimal getTotalPendapatan();
    BigDecimal getTotalTunai();
    BigDecimal getTotalQris();
    BigDecimal getRataRataTransaksi();
}
