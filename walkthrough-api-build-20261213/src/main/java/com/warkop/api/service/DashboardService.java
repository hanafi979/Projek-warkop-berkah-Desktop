package com.warkop.api.service;

import com.warkop.api.dto.DashboardSummaryResponse;
import com.warkop.api.dto.PenjualanTerbaruResponse;
import com.warkop.api.entity.Penjualan;
import com.warkop.api.repository.KategoriRepository;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.PenjualanDashboardMetrics;
import com.warkop.api.repository.PenjualanRepository;
import com.warkop.api.repository.ProdukRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

    private final ProdukRepository produkRepository;
    private final KategoriRepository kategoriRepository;
    private final PegawaiRepository pegawaiRepository;
    private final PenjualanRepository penjualanRepository;

    public DashboardService(ProdukRepository produkRepository,
            KategoriRepository kategoriRepository,
            PegawaiRepository pegawaiRepository,
            PenjualanRepository penjualanRepository) {
        this.produkRepository = produkRepository;
        this.kategoriRepository = kategoriRepository;
        this.pegawaiRepository = pegawaiRepository;
        this.penjualanRepository = penjualanRepository;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getSummary() {
        PenjualanDashboardMetrics metrics = penjualanRepository.getDashboardMetrics();
        List<PenjualanTerbaruResponse> recentSales = penjualanRepository
                .findTop5ByOrderByTanggalPenjualanDescIdPenjualanDesc()
                .stream()
                .map(this::toRecentResponse)
                .toList();

        return new DashboardSummaryResponse(
                produkRepository.count(),
                kategoriRepository.count(),
                pegawaiRepository.countByAktifTrue(),
                metrics.getTotalTransaksi() == null ? 0 : metrics.getTotalTransaksi(),
                metrics.getTotalPendapatan() == null
                        ? BigDecimal.ZERO : metrics.getTotalPendapatan(),
                recentSales);
    }

    private PenjualanTerbaruResponse toRecentResponse(Penjualan penjualan) {
        return new PenjualanTerbaruResponse(
                penjualan.getIdPenjualan(),
                penjualan.getTanggalPenjualan(),
                penjualan.getPegawai().getNamaPegawai(),
                penjualan.getTotal());
    }
}
