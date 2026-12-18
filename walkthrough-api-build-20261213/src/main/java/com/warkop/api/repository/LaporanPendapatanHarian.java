package com.warkop.api.repository;

import java.math.BigDecimal;
import java.sql.Date;

public interface LaporanPendapatanHarian {
    Date getTanggal();
    Long getJumlahTransaksi();
    BigDecimal getTotalPendapatan();
}
