package com.warkop.api.exception;

public class NamaKategoriDuplikatException extends RuntimeException {

    public NamaKategoriDuplikatException() {
        super("Nama kategori sudah digunakan.");
    }
}
