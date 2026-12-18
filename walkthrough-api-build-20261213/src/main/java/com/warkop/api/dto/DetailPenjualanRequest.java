
package com.warkop.api.dto;

public class DetailPenjualanRequest {

    private Integer idProduk;
    private Integer kuantitas;

    public DetailPenjualanRequest() {
    }

    public Integer getIdProduk() {
        return idProduk;
    }

    public void setIdProduk(Integer idProduk) {
        this.idProduk = idProduk;
    }

    public Integer getKuantitas() {
        return kuantitas;
    }

    public void setKuantitas(Integer kuantitas) {
        this.kuantitas = kuantitas;
    }
}
