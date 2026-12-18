package com.warkop.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class PenjualanTerbaruResponse {

    private Long idPenjualan;
    private LocalDateTime tanggalPenjualan;
    private String namaPegawai;
    private BigDecimal total;

    public PenjualanTerbaruResponse() {
    }

    public PenjualanTerbaruResponse(Long idPenjualan,
            LocalDateTime tanggalPenjualan, String namaPegawai, BigDecimal total) {
        this.idPenjualan = idPenjualan;
        this.tanggalPenjualan = tanggalPenjualan;
        this.namaPegawai = namaPegawai;
        this.total = total;
    }

    public Long getIdPenjualan() { return idPenjualan; }
    public LocalDateTime getTanggalPenjualan() { return tanggalPenjualan; }
    public String getNamaPegawai() { return namaPegawai; }
    public BigDecimal getTotal() { return total; }
}
