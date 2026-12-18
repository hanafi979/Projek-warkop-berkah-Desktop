package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.warkop.api.dto.DashboardSummaryResponse;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Read-only checks of dashboard summaries against the configured MariaDB. */
@SpringBootTest
class DashboardSummaryIntegrationTest {

    @Autowired private DashboardService dashboardService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void summaryMatchesReadOnlyDatabaseAggregatesAndFiveLatestIds() {
        DashboardSummaryResponse summary = dashboardService.getSummary();

        assertEquals(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM produk", Long.class), summary.getTotalProduk());
        assertEquals(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM kategori", Long.class), summary.getTotalKategori());
        assertEquals(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pegawai WHERE aktif = TRUE", Long.class),
                summary.getTotalPegawaiAktif());
        assertEquals(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM penjualan", Long.class), summary.getTotalTransaksi());

        BigDecimal expectedRevenue = jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(CASE
                    WHEN LOWER(status) = 'selesai' THEN total
                    ELSE 0
                END), 0)
                FROM penjualan
                """, BigDecimal.class);
        assertEquals(0, expectedRevenue.compareTo(summary.getTotalPendapatan()));

        List<Long> expectedLatestIds = jdbcTemplate.query("""
                SELECT id_penjualan
                FROM penjualan
                ORDER BY tanggal_penjualan DESC, id_penjualan DESC
                LIMIT 5
                """, (resultSet, rowNumber) -> resultSet.getLong("id_penjualan"));
        assertEquals(expectedLatestIds,
                summary.getPenjualanTerbaru().stream()
                        .map(item -> item.getIdPenjualan()).toList());
        assertEquals(Math.min(5, summary.getTotalTransaksi()),
                summary.getPenjualanTerbaru().size());
    }
}
