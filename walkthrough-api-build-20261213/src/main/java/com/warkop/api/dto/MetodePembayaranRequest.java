package com.warkop.api.dto;

/** Request used when a cashier confirms a pending sale's payment. */
public class MetodePembayaranRequest {

    private String metode;

    public MetodePembayaranRequest() {
    }

    public String getMetode() {
        return metode;
    }

    public void setMetode(String metode) {
        this.metode = metode;
    }
}
