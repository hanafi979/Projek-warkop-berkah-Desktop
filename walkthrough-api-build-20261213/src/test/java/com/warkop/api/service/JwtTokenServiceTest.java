package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.Date;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class JwtTokenServiceTest {

    private static final byte[] SECRET = new byte[32];
    private static final String SECRET_BASE64 = Base64.getEncoder().encodeToString(SECRET);

    @Test
    void createsAndValidatesExpectedClaimsAndFifteenMinuteLifetime() {
        JwtTokenService service = new JwtTokenService(SECRET_BASE64);
        byte[] sid = new byte[16];
        Instant issuedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);

        String token = service.createAccessToken(17, "kasir", sid, issuedAt);
        Claims claims = service.validateAccessToken(token);

        assertEquals("17", claims.getSubject());
        assertEquals(17, claims.get("idPegawai", Integer.class));
        assertEquals("kasir", claims.get("role", String.class));
        assertEquals(Base64.getUrlEncoder().withoutPadding().encodeToString(sid),
                claims.get("sid", String.class));
        assertEquals(JwtTokenService.ISSUER, claims.getIssuer());
        assertEquals(JwtTokenService.AUDIENCE, claims.getAudience().iterator().next());
        assertEquals(issuedAt, claims.getIssuedAt().toInstant());
        assertEquals(issuedAt.plusSeconds(900), claims.getExpiration().toInstant());
    }

    @Test
    void rejectsMissingInvalidAndShortSecrets() {
        assertThrows(IllegalStateException.class, () -> new JwtTokenService(""));
        assertThrows(IllegalStateException.class, () -> new JwtTokenService("not-base64!"));
        assertThrows(IllegalStateException.class, () -> new JwtTokenService(
                Base64.getEncoder().encodeToString(new byte[31])));
    }

    @Test
    void rejectsExpiredToken() {
        JwtTokenService service = new JwtTokenService(SECRET_BASE64);
        Instant issuedAt = Instant.parse("2020-01-01T00:00:00Z");
        String expired = Jwts.builder()
                .subject("17")
                .claim("idPegawai", 17)
                .claim("role", "kasir")
                .claim("sid", Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(new byte[16]))
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(issuedAt.plusSeconds(900)))
                .issuer(JwtTokenService.ISSUER)
                .audience().add(JwtTokenService.AUDIENCE).and()
                .signWith(new SecretKeySpec(SECRET, "HmacSHA256"), Jwts.SIG.HS256)
                .compact();

        assertThrows(JwtException.class, () -> service.validateAccessToken(expired));
    }

    @Test
    void acceptsTokenWithMaximum900SecondLifetime() {
        JwtTokenService service = new JwtTokenService(SECRET_BASE64);
        Instant issuedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        String valid = token("17", 17, "kasir",
                Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]),
                issuedAt, issuedAt.plusSeconds(900), SECRET);

        Claims claims = service.validateAccessToken(valid);

        assertEquals(issuedAt.plusSeconds(900), claims.getExpiration().toInstant());
    }

    @Test
    void rejectsTokenWithLifetimeOf901Seconds() {
        JwtTokenService service = new JwtTokenService(SECRET_BASE64);
        Instant issuedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        String token = token("17", 17, "kasir",
                Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]),
                issuedAt, issuedAt.plusSeconds(901), SECRET);

        assertThrows(JwtException.class, () -> service.validateAccessToken(token));
    }

    @Test
    void rejectsTokenWithMuchLongerLifetime() {
        JwtTokenService service = new JwtTokenService(SECRET_BASE64);
        Instant issuedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        String token = token("17", 17, "kasir",
                Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]),
                issuedAt, issuedAt.plusSeconds(30L * 24 * 60 * 60), SECRET);

        assertThrows(JwtException.class, () -> service.validateAccessToken(token));
    }

    @Test
    void rejectsExpirationBeforeOrEqualToIssuedAt() {
        JwtTokenService service = new JwtTokenService(SECRET_BASE64);
        Instant issuedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        String sid = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]);
        String beforeIssuedAt = token("17", 17, "kasir", sid,
                issuedAt, issuedAt.minusSeconds(1), SECRET);
        String equalToIssuedAt = token("17", 17, "kasir", sid,
                issuedAt, issuedAt, SECRET);

        assertThrows(JwtException.class, () -> service.validateAccessToken(beforeIssuedAt));
        assertThrows(JwtException.class, () -> service.validateAccessToken(equalToIssuedAt));
    }

    @Test
    void rejectsMalformedIdentityRoleAndSessionClaims() {
        JwtTokenService service = new JwtTokenService(SECRET_BASE64);
        Instant issuedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        String validSid = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]);

        assertThrows(JwtException.class, () -> service.validateAccessToken(token(
                "18", 17, "kasir", validSid, issuedAt, SECRET)));
        assertThrows(JwtException.class, () -> service.validateAccessToken(token(
                "17", 17, "superadmin", validSid, issuedAt, SECRET)));
        assertThrows(JwtException.class, () -> service.validateAccessToken(token(
                "17", 17, "kasir", "not-a-session-id", issuedAt, SECRET)));
        assertThrows(JwtException.class, () -> service.validateAccessToken(token(
                "17", 17, "kasir", validSid, issuedAt.plusSeconds(60), SECRET)));
        assertThrows(JwtException.class, () -> service.validateAccessToken(token(
                "17", 17, "kasir", validSid, issuedAt,
                new byte[]{1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0})));
        String fractionalId = Jwts.builder().subject("17")
                .claim("idPegawai", new BigDecimal("17.5"))
                .claim("role", "kasir").claim("sid", validSid)
                .issuedAt(Date.from(issuedAt)).expiration(Date.from(issuedAt.plusSeconds(900)))
                .issuer(JwtTokenService.ISSUER).audience().add(JwtTokenService.AUDIENCE).and()
                .signWith(new SecretKeySpec(SECRET, "HmacSHA256"), Jwts.SIG.HS256).compact();
        assertThrows(JwtException.class, () -> service.validateAccessToken(fractionalId));
    }

    private String token(String subject, Integer id, String role, String sid,
            Instant issuedAt, byte[] signingSecret) {
        return token(subject, id, role, sid, issuedAt, issuedAt.plusSeconds(900), signingSecret);
    }

    private String token(String subject, Integer id, String role, String sid,
            Instant issuedAt, Instant expiration, byte[] signingSecret) {
        return Jwts.builder()
                .subject(subject)
                .claim("idPegawai", id)
                .claim("role", role)
                .claim("sid", sid)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiration))
                .issuer(JwtTokenService.ISSUER)
                .audience().add(JwtTokenService.AUDIENCE).and()
                .signWith(new SecretKeySpec(signingSecret, "HmacSHA256"), Jwts.SIG.HS256)
                .compact();
    }
}
