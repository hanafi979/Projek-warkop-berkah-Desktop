
package com.warkop.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class PenjualanResponse {

    private Long idPenjualan;
    private Integer idPegawai;
    private String namaPegawai;
    private LocalDateTime tanggalPenjualan;
    private BigDecimal total;
    private String status;
    private List<DetailPenjualanResponse> detail;
    private PembayaranResponse pembayaran;

    public PenjualanResponse() {
    }

    public PenjualanResponse(
            Long idPenjualan,
            Integer idPegawai,
            String namaPegawai,
            LocalDateTime tanggalPenjualan,
            BigDecimal total,
            String status,
            List<DetailPenjualanResponse> detail,
            PembayaranResponse pembayaran) {

        this.idPenjualan = idPenjualan;
        this.idPegawai = idPegawai;
        this.namaPegawai = namaPegawai;
        this.tanggalPenjualan = tanggalPenjualan;
        this.total = total;
        this.status = status;
        this.detail = detail;
        this.pembayaran = pembayaran;
    }

    public Long getIdPenjualan() {
        return idPenjualan;
    }

    public Integer getIdPegawai() {
        return idPegawai;
    }

    public String getNamaPegawai() {
        return namaPegawai;
    }

    public LocalDateTime getTanggalPenjualan() {
        return tanggalPenjualan;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public String getStatus() {
        return status;
    }

    public List<DetailPenjualanResponse> getDetail() {
        return detail;
    }

    public PembayaranResponse getPembayaran() {
        return pembayaran;
    }
}
