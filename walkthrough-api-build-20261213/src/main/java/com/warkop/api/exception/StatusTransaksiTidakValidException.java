package com.warkop.api.exception;

/** Indicates that a sale is not in a state that permits the requested action. */
public class StatusTransaksiTidakValidException extends RuntimeException {

    public StatusTransaksiTidakValidException(String message) {
        super(message);
    }
}
