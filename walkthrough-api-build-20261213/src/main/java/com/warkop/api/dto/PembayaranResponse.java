
package com.warkop.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class PembayaranResponse {

    private Long idPembayaran;
    private String metode;
    private BigDecimal jumlahBayar;
    private LocalDateTime tanggalPembayaran;

    public PembayaranResponse(
            Long idPembayaran,
            String metode,
            BigDecimal jumlahBayar,
            LocalDateTime tanggalPembayaran) {

        this.idPembayaran = idPembayaran;
        this.metode = metode;
        this.jumlahBayar = jumlahBayar;
        this.tanggalPembayaran = tanggalPembayaran;
    }

    public Long getIdPembayaran() {
        return idPembayaran;
    }

    public String getMetode() {
        return metode;
    }

    public BigDecimal getJumlahBayar() {
        return jumlahBayar;
    }

    public LocalDateTime getTanggalPembayaran() {
        return tanggalPembayaran;
    }
}
