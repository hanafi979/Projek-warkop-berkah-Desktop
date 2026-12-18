package com.warkop.api.exception;

public class KredensialTidakValidException extends RuntimeException {

    public KredensialTidakValidException() {
        super("Username atau password tidak valid.");
    }
}
