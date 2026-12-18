package com.warkop.api.security;

/** Authenticated identity established from validated access-token claims. */
public record ApiPrincipal(Integer idPegawai, String role, String sid) {
}
