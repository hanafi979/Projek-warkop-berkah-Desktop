package com.warkop.api.dto;

import java.math.BigDecimal;
import java.util.List;

public class DashboardSummaryResponse {

    private long totalProduk;
    private long totalKategori;
    private long totalPegawaiAktif;
    private long totalTransaksi;
    private BigDecimal totalPendapatan;
    private List<PenjualanTerbaruResponse> penjualanTerbaru;

    public DashboardSummaryResponse() {
    }

    public DashboardSummaryResponse(long totalProduk, long totalKategori,
            long totalPegawaiAktif, long totalTransaksi,
            BigDecimal totalPendapatan,
            List<PenjualanTerbaruResponse> penjualanTerbaru) {
        this.totalProduk = totalProduk;
        this.totalKategori = totalKategori;
        this.totalPegawaiAktif = totalPegawaiAktif;
        this.totalTransaksi = totalTransaksi;
        this.totalPendapatan = totalPendapatan;
        this.penjualanTerbaru = penjualanTerbaru;
    }

    public long getTotalProduk() { return totalProduk; }
    public long getTotalKategori() { return totalKategori; }
    public long getTotalPegawaiAktif() { return totalPegawaiAktif; }
    public long getTotalTransaksi() { return totalTransaksi; }
    public BigDecimal getTotalPendapatan() { return totalPendapatan; }
    public List<PenjualanTerbaruResponse> getPenjualanTerbaru() { return penjualanTerbaru; }
}
