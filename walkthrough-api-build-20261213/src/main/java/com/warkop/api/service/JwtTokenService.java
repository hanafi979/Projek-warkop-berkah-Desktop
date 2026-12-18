package com.warkop.api.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtTokenService {

    public static final Duration ACCESS_TOKEN_LIFETIME = Duration.ofMinutes(15);
    public static final String ISSUER = "sistem-informasi-warkop-api";
    public static final String AUDIENCE = "sistem-informasi-warkop-desktop";
    private static final String SIGNATURE_ALGORITHM = "HS256";

    private final SecretKey secretKey;

    public JwtTokenService(@Value("${JWT_SECRET_BASE64:}") String secretBase64) {
        this.secretKey = loadSecret(secretBase64);
    }

    public String createAccessToken(Integer idPegawai, String peran, byte[] sessionId) {
        Instant issuedAt = Instant.now();
        return createAccessToken(idPegawai, peran, sessionId, issuedAt);
    }

    String createAccessToken(
            Integer idPegawai, String peran, byte[] sessionId, Instant issuedAt) {
        if (idPegawai == null || peran == null || sessionId == null || sessionId.length != 16) {
            throw new IllegalArgumentException("Data klaim token tidak valid.");
        }
        Instant expiresAt = issuedAt.plus(ACCESS_TOKEN_LIFETIME);
        String sid = Base64.getUrlEncoder().withoutPadding().encodeToString(sessionId);

        return Jwts.builder()
                .subject(idPegawai.toString())
                .claim("idPegawai", idPegawai)
                .claim("role", peran)
                .claim("sid", sid)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .issuer(ISSUER)
                .audience().add(AUDIENCE).and()
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    /** Validates signature, fixed algorithm, issuer, audience, and expiration. */
    public Claims validateAccessToken(String token) {
        if (token == null || token.isBlank()) {
            throw new JwtException("JWT tidak valid.");
        }

        Jws<Claims> parsed = Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(ISSUER)
                .requireAudience(AUDIENCE)
                .build()
                .parseSignedClaims(token);

        if (!SIGNATURE_ALGORITHM.equals(parsed.getHeader().getAlgorithm())) {
            throw new JwtException("Algoritma JWT tidak valid.");
        }
        Claims claims = parsed.getPayload();
        try {
            String subject = claims.getSubject();
            Object rawId = claims.get("idPegawai");
            String role = claims.get("role", String.class);
            String sid = claims.get("sid", String.class);
            Date issuedAt = claims.getIssuedAt();
            Date expiration = claims.getExpiration();
            if (subject == null || rawId == null || role == null || sid == null
                    || issuedAt == null || expiration == null) {
                throw new JwtException("Klaim JWT tidak lengkap.");
            }
            if (!(rawId instanceof Integer || rawId instanceof Long)
                    || ((Number) rawId).longValue() <= 0
                    || ((Number) rawId).longValue() > Integer.MAX_VALUE
                    || !Integer.toString(((Number) rawId).intValue()).equals(subject)) {
                throw new JwtException("Klaim identitas JWT tidak valid.");
            }
            if (!"admin".equals(role) && !"kasir".equals(role)) {
                throw new JwtException("Role JWT tidak valid.");
            }
            byte[] decodedSid = Base64.getUrlDecoder().decode(sid);
            if (decodedSid.length != 16
                    || !Base64.getUrlEncoder().withoutPadding().encodeToString(decodedSid).equals(sid)) {
                throw new JwtException("Session ID JWT tidak valid.");
            }
            Instant issuedInstant = issuedAt.toInstant();
            Instant expirationInstant = expiration.toInstant();
            Duration tokenLifetime = Duration.between(issuedInstant, expirationInstant);
            if (issuedInstant.isAfter(Instant.now())
                    || !expirationInstant.isAfter(issuedInstant)
                    || tokenLifetime.compareTo(ACCESS_TOKEN_LIFETIME) > 0) {
                throw new JwtException("Waktu JWT tidak valid.");
            }
        } catch (JwtException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new JwtException("Klaim JWT malformed.", ex);
        }
        return claims;
    }

    private SecretKey loadSecret(String secretBase64) {
        if (secretBase64 == null || secretBase64.isBlank()) {
            throw new IllegalStateException(
                    "Environment variable JWT_SECRET_BASE64 wajib diisi.");
        }
        final byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(secretBase64);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(
                    "JWT_SECRET_BASE64 harus berisi Base64 yang valid.", ex);
        }
        if (decoded.length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET_BASE64 harus memuat minimal 256 bit.");
        }
        return new SecretKeySpec(decoded, "HmacSHA256");
    }
}
