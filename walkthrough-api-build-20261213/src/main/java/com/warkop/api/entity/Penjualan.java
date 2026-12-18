
package com.warkop.api.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "penjualan")
public class Penjualan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_penjualan")
    private Long idPenjualan;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pegawai", nullable = false)
    private Pegawai pegawai;

    @OneToOne(mappedBy = "penjualan", fetch = FetchType.LAZY)
    private Pembayaran pembayaran;

    @Column(name = "tanggal_penjualan")
    private LocalDateTime tanggalPenjualan;

    @Column(name = "total", precision = 14, scale = 2)
    private BigDecimal total;

    @Column(name = "status", length = 20)
    private String status;

    public Penjualan() {
    }

    @PrePersist
    protected void saatSebelumDisimpan() {
        if (tanggalPenjualan == null) {
            tanggalPenjualan = LocalDateTime.now();
        }

        if (total == null) {
            total = BigDecimal.ZERO;
        }

        if (status == null) {
            status = "selesai";
        }
    }

    public Long getIdPenjualan() {
        return idPenjualan;
    }

    public void setIdPenjualan(Long idPenjualan) {
        this.idPenjualan = idPenjualan;
    }

    public Pegawai getPegawai() {
        return pegawai;
    }

    public void setPegawai(Pegawai pegawai) {
        this.pegawai = pegawai;
    }

    public Pembayaran getPembayaran() {
        return pembayaran;
    }

    public void setPembayaran(Pembayaran pembayaran) {
        this.pembayaran = pembayaran;
    }

    public LocalDateTime getTanggalPenjualan() {
        return tanggalPenjualan;
    }

    public void setTanggalPenjualan(LocalDateTime tanggalPenjualan) {
        this.tanggalPenjualan = tanggalPenjualan;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
