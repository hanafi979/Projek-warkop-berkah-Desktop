package com.warkop.api.dto;

import java.time.LocalDateTime;

public class PegawaiResponse {

    private Integer idPegawai;
    private String namaPegawai;
    private String username;
    private String peran;
    private String telepon;
    private Boolean aktif;
    private LocalDateTime dibuatPada;

    public PegawaiResponse() {
    }

    public PegawaiResponse(Integer idPegawai, String namaPegawai,
            String username, String peran, String telepon,
            Boolean aktif, LocalDateTime dibuatPada) {

        this.idPegawai = idPegawai;
        this.namaPegawai = namaPegawai;
        this.username = username;
        this.peran = peran;
        this.telepon = telepon;
        this.aktif = aktif;
        this.dibuatPada = dibuatPada;
    }

    public Integer getIdPegawai() {
        return idPegawai;
    }

    public String getNamaPegawai() {
        return namaPegawai;
    }

    public String getUsername() {
        return username;
    }

    public String getPeran() {
        return peran;
    }

    public String getTelepon() {
        return telepon;
    }

    public Boolean getAktif() {
        return aktif;
    }

    public LocalDateTime getDibuatPada() {
        return dibuatPada;
    }
}