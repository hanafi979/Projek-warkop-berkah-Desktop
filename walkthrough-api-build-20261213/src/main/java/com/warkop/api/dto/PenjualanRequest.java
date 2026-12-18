
package com.warkop.api.dto;

import java.util.List;

public class PenjualanRequest {

    private Integer idPegawai;
    private String metode;
    private List<DetailPenjualanRequest> detail;

    public PenjualanRequest() {
    }

    public Integer getIdPegawai() {
        return idPegawai;
    }

    public void setIdPegawai(Integer idPegawai) {
        this.idPegawai = idPegawai;
    }

    public String getMetode() {
        return metode;
    }

    public void setMetode(String metode) {
        this.metode = metode;
    }

    public List<DetailPenjualanRequest> getDetail() {
        return detail;
    }

    public void setDetail(List<DetailPenjualanRequest> detail) {
        this.detail = detail;
    }
}
