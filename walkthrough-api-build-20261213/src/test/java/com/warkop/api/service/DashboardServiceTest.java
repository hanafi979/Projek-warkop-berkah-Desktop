package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.warkop.api.dto.DashboardSummaryResponse;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.Penjualan;
import com.warkop.api.repository.KategoriRepository;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.PenjualanDashboardMetrics;
import com.warkop.api.repository.PenjualanRepository;
import com.warkop.api.repository.ProdukRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class DashboardServiceTest {

    @Test
    void mapsSummaryAggregatesAndOnlyDashboardFieldsFromRecentSales() {
        ProdukRepository products = mock(ProdukRepository.class);
        KategoriRepository categories = mock(KategoriRepository.class);
        PegawaiRepository employees = mock(PegawaiRepository.class);
        PenjualanRepository sales = mock(PenjualanRepository.class);
        when(products.count()).thenReturn(12L);
        when(categories.count()).thenReturn(4L);
        when(employees.countByAktifTrue()).thenReturn(3L);

        PenjualanDashboardMetrics metrics = new PenjualanDashboardMetrics() {
            @Override public Long getTotalTransaksi() { return 80L; }
            @Override public BigDecimal getTotalPendapatan() { return new BigDecimal("1250.50"); }
        };
        when(sales.getDashboardMetrics()).thenReturn(metrics);

        Pegawai pegawai = new Pegawai();
        pegawai.setNamaPegawai("Kasir Uji");
        Penjualan recent = new Penjualan();
        recent.setIdPenjualan(80L);
        recent.setPegawai(pegawai);
        recent.setTanggalPenjualan(LocalDateTime.parse("2026-12-09T10:00:00"));
        recent.setTotal(new BigDecimal("25.00"));
        when(sales.findTop5ByOrderByTanggalPenjualanDescIdPenjualanDesc())
                .thenReturn(List.of(recent));

        DashboardSummaryResponse result = new DashboardService(
                products, categories, employees, sales).getSummary();

        assertEquals(12L, result.getTotalProduk());
        assertEquals(4L, result.getTotalKategori());
        assertEquals(3L, result.getTotalPegawaiAktif());
        assertEquals(80L, result.getTotalTransaksi());
        assertEquals(new BigDecimal("1250.50"), result.getTotalPendapatan());
        assertEquals(1, result.getPenjualanTerbaru().size());
        assertEquals(80L, result.getPenjualanTerbaru().get(0).getIdPenjualan());
        assertEquals("Kasir Uji", result.getPenjualanTerbaru().get(0).getNamaPegawai());
        assertEquals(new BigDecimal("25.00"), result.getPenjualanTerbaru().get(0).getTotal());
    }
}
