package com.warkop.api.dto;

public class KategoriResponse {

    private Integer idKategori;
    private String namaKategori;
    private String deskripsi;

    public KategoriResponse(
            Integer idKategori,
            String namaKategori,
            String deskripsi) {
        this.idKategori = idKategori;
        this.namaKategori = namaKategori;
        this.deskripsi = deskripsi;
    }

    public Integer getIdKategori() {
        return idKategori;
    }

    public String getNamaKategori() {
        return namaKategori;
    }

    public String getDeskripsi() {
        return deskripsi;
    }
}
