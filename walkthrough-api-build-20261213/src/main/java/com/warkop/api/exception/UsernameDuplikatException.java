package com.warkop.api.exception;

public class UsernameDuplikatException extends RuntimeException {

    public UsernameDuplikatException() {
        super("Username sudah digunakan.");
    }
}
