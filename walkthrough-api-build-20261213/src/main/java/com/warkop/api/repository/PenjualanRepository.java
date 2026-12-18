
package com.warkop.api.repository;

import com.warkop.api.entity.Penjualan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

@Repository
public interface PenjualanRepository extends JpaRepository<Penjualan, Long> {

    @EntityGraph(attributePaths = "pegawai")
    @Query("SELECT p FROM Penjualan p")
    java.util.List<Penjualan> findAllWithPegawai();

    @Query("""
            SELECT COUNT(p) AS totalTransaksi,
                   COALESCE(SUM(CASE
                       WHEN LOWER(p.status) = 'selesai' THEN p.total
                       ELSE 0
                   END), 0) AS totalPendapatan
            FROM Penjualan p
            """)
    PenjualanDashboardMetrics getDashboardMetrics();

    @Query("""
            SELECT COUNT(b.idPembayaran) AS jumlahTransaksi,
                   COALESCE(SUM(b.jumlahBayar), 0) AS totalPendapatan,
                   COALESCE(SUM(CASE WHEN UPPER(b.metode) = 'TUNAI' THEN b.jumlahBayar ELSE 0 END), 0) AS totalTunai,
                   COALESCE(SUM(CASE WHEN UPPER(b.metode) = 'QRIS' THEN b.jumlahBayar ELSE 0 END), 0) AS totalQris,
                   COALESCE(AVG(b.jumlahBayar), 0) AS rataRataTransaksi
            FROM Pembayaran b JOIN b.penjualan p
            WHERE p.status = 'selesai'
              AND b.tanggalPembayaran >= :awal AND b.tanggalPembayaran < :akhir
            """)
    LaporanPendapatanMetrics aggregateRevenue(@Param("awal") LocalDateTime awal,
            @Param("akhir") LocalDateTime akhir);

    @Query("""
            SELECT FUNCTION('DATE', b.tanggalPembayaran) AS tanggal,
                   COUNT(b.idPembayaran) AS jumlahTransaksi,
                   COALESCE(SUM(b.jumlahBayar), 0) AS totalPendapatan
            FROM Pembayaran b JOIN b.penjualan p
            WHERE p.status = 'selesai'
              AND b.tanggalPembayaran >= :awal AND b.tanggalPembayaran < :akhir
            GROUP BY FUNCTION('DATE', b.tanggalPembayaran)
            ORDER BY FUNCTION('DATE', b.tanggalPembayaran)
            """)
    List<LaporanPendapatanHarian> aggregateDailyRevenue(@Param("awal") LocalDateTime awal,
            @Param("akhir") LocalDateTime akhir);

    @EntityGraph(attributePaths = "pegawai")
    List<Penjualan> findTop5ByOrderByTanggalPenjualanDescIdPenjualanDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Penjualan p WHERE p.idPenjualan = :id")
    Optional<Penjualan> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = "pegawai")
    List<Penjualan> findByStatusOrderByTanggalPenjualanDescIdPenjualanDesc(String status);
}
