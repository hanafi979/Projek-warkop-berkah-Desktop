package com.warkop.desktop;

/** Refresh token and non-secret identity metadata persisted in the OS credential vault. */
public record StoredSession(String refreshToken, Integer idPegawai, String namaPegawai, String peran) {
}
