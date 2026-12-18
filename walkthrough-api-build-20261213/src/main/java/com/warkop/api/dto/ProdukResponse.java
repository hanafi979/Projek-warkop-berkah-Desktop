
package com.warkop.api.dto;

import java.math.BigDecimal;

public class ProdukResponse {

    private Integer idProduk;
    private Integer idKategori;
    private String namaKategori;
    private String namaProduk;
    private BigDecimal harga;
    private Integer stok;
    private Boolean aktif;

    public ProdukResponse() {
    }

    public ProdukResponse(
            Integer idProduk,
            Integer idKategori,
            String namaKategori,
            String namaProduk,
            BigDecimal harga,
            Integer stok,
            Boolean aktif) {

        this.idProduk = idProduk;
        this.idKategori = idKategori;
        this.namaKategori = namaKategori;
        this.namaProduk = namaProduk;
        this.harga = harga;
        this.stok = stok;
        this.aktif = aktif;
    }

    public Integer getIdProduk() {
        return idProduk;
    }

    public Integer getIdKategori() {
        return idKategori;
    }

    public String getNamaKategori() {
        return namaKategori;
    }

    public String getNamaProduk() {
        return namaProduk;
    }

    public BigDecimal getHarga() {
        return harga;
    }

    public Integer getStok() {
        return stok;
    }

    public Boolean getAktif() {
        return aktif;
    }
}
