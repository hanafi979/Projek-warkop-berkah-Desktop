package com.warkop.api.dto;

import java.math.BigDecimal;

public class DetailPenjualanResponse {

    private Integer idProduk;
    private String namaProduk;
    private Integer kuantitas;
    private BigDecimal hargaSatuan;
    private BigDecimal subtotal;

    public DetailPenjualanResponse(
            Integer idProduk,
            String namaProduk,
            Integer kuantitas,
            BigDecimal hargaSatuan,
            BigDecimal subtotal) {

        this.idProduk = idProduk;
        this.namaProduk = namaProduk;
        this.kuantitas = kuantitas;
        this.hargaSatuan = hargaSatuan;
        this.subtotal = subtotal;
    }

    public Integer getIdProduk() {
        return idProduk;
    }

    public String getNamaProduk() {
        return namaProduk;
    }

    public Integer getKuantitas() {
        return kuantitas;
    }

    public BigDecimal getHargaSatuan() {
        return hargaSatuan;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }
}