package com.warkop.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class LoginResponse {

    private final String accessToken;
    private final String refreshToken;
    @JsonProperty("expires_in")
    private final long expiresIn;
    private final Integer idPegawai;
    private final String namaPegawai;
    private final String peran;

    public LoginResponse(String accessToken, String refreshToken, long expiresIn,
            Integer idPegawai, String namaPegawai, String peran) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresIn = expiresIn;
        this.idPegawai = idPegawai;
        this.namaPegawai = namaPegawai;
        this.peran = peran;
    }

    public String getAccessToken() { return accessToken; }
    public String getRefreshToken() { return refreshToken; }
    public long getExpiresIn() { return expiresIn; }
    public Integer getIdPegawai() { return idPegawai; }
    public String getNamaPegawai() { return namaPegawai; }
    public String getPeran() { return peran; }
}
