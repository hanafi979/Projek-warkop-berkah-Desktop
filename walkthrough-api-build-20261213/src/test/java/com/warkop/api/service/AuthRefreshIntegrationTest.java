package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.warkop.api.entity.RefreshTokenRecord;
import com.warkop.api.dto.PegawaiRequest;
import com.warkop.api.dto.PegawaiResponse;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.RefreshTokenRepository;
import com.warkop.api.dto.TokenRefreshResponse;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.PreparedStatement;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Integration checks against the configured MariaDB without DDL. */
@SpringBootTest
class AuthRefreshIntegrationTest {

    @Autowired private AuthService authService;
    @Autowired private PegawaiService pegawaiService;
    @Autowired private PegawaiRepository pegawaiRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private PlatformTransactionManager transactionManager;

    private byte[] sessionId;
    private String originalRefreshToken;
    private Integer pegawaiId;
    private CountDownLatch refreshStart;
    private ExecutorService refreshExecutor;

    @BeforeEach
    void createIsolatedSession() throws Exception {
        sessionId = new byte[16];
        new SecureRandom().nextBytes(sessionId);

        // Create and commit a dedicated active employee through the normal PBKDF2 path.
        // The generated password is only a fixture and is never logged or used for login.
        byte[] fixturePasswordBytes = new byte[32];
        new SecureRandom().nextBytes(fixturePasswordBytes);
        String fixturePassword = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(fixturePasswordBytes);
        PegawaiRequest request = new PegawaiRequest();
        request.setNamaPegawai("Refresh Integration Fixture");
        request.setUsername("refresh_it_" + UUID.randomUUID().toString().replace("-", ""));
        request.setPassword(fixturePassword);
        request.setPeran("kasir");
        request.setTelepon(null);
        request.setAktif(true);
        PegawaiResponse employee;
        try {
            employee = pegawaiService.tambahPegawai(request);
        } finally {
            Arrays.fill(fixturePasswordBytes, (byte) 0);
        }
        pegawaiId = employee.getIdPegawai();

        byte[] tokenBytes = new byte[32];
        new SecureRandom().nextBytes(tokenBytes);
        originalRefreshToken = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(tokenBytes);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        RefreshTokenRecord record = new RefreshTokenRecord();
        record.setSessionId(sessionId);
        record.setPegawai(pegawaiRepository.getReferenceById(pegawaiId));
        byte[] tokenHash = MessageDigest.getInstance("SHA-256").digest(tokenBytes);
        record.setTokenHash(tokenHash);
        Arrays.fill(tokenBytes, (byte) 0);
        record.setCreatedAt(now);
        record.setExpiresAt(now.plusDays(30));
        refreshTokenRepository.saveAndFlush(record);
    }

    @AfterEach
    void deleteOnlyIsolatedSessionRowsAndFixtureEmployee() throws Exception {
        if (refreshStart != null) refreshStart.countDown();
        if (refreshExecutor != null) {
            refreshExecutor.shutdown();
            if (!refreshExecutor.awaitTermination(30, TimeUnit.SECONDS)) {
                refreshExecutor.shutdownNow();
                if (!refreshExecutor.awaitTermination(30, TimeUnit.SECONDS)) {
                    // Do not delete rows while a worker may still be using the fixture.
                    throw new IllegalStateException(
                            "Refresh worker did not stop; isolated fixture cleanup was deferred.");
                }
            }
        }

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            if (sessionId != null) {
                jdbcTemplate.update(connection -> {
                    PreparedStatement statement = connection.prepareStatement(
                            "DELETE FROM refresh_token_session WHERE session_id = ?");
                    statement.setBytes(1, sessionId);
                    return statement;
                });
            }
            if (pegawaiId != null) pegawaiRepository.deleteById(pegawaiId);
        });
    }

    @Test
    void reuseRevocationCommitsBeforeRejectedResultReturns() throws Exception {
        Optional<TokenRefreshResponse> first = authService.refresh(originalRefreshToken);
        assertTrue(first.isPresent());

        Optional<TokenRefreshResponse> replay = authService.refresh(originalRefreshToken);
        assertFalse(replay.isPresent());

        List<RefreshTokenRecord> records = refreshTokenRepository
                .findAllBySessionIdOrderByCreatedAtAsc(sessionId);
        assertEquals(2, records.size());
        assertTrue(records.get(0).getUsedAt() != null);
        assertTrue(records.get(0).getReplacedBy() != null);
        byte[] rotatedTokenBytes = Base64.getUrlDecoder().decode(
                first.orElseThrow().getRefreshToken());
        byte[] rotatedTokenHash = MessageDigest.getInstance("SHA-256")
                .digest(rotatedTokenBytes);
        assertTrue(MessageDigest.isEqual(rotatedTokenHash, records.get(1).getTokenHash()));
        assertTrue(records.stream().allMatch(record -> record.getRevokedAt() != null));
        assertTrue(records.stream().allMatch(record -> "reuse".equals(record.getRevokeReason())));
    }

    @Test
    void concurrentRefreshHasOneRotationThenDetectsReuseAndRevokesSession() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        refreshExecutor = Executors.newFixedThreadPool(2);
        refreshStart = start;
        Future<Optional<TokenRefreshResponse>> first = concurrentRefresh(ready, start);
        Future<Optional<TokenRefreshResponse>> second = concurrentRefresh(ready, start);

        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();
        Optional<TokenRefreshResponse> firstResult = first.get(30, TimeUnit.SECONDS);
        Optional<TokenRefreshResponse> secondResult = second.get(30, TimeUnit.SECONDS);

        assertEquals(1, (firstResult.isPresent() ? 1 : 0)
                + (secondResult.isPresent() ? 1 : 0));
        assertEquals(2, refreshTokenRepository
                .findAllBySessionIdOrderByCreatedAtAsc(sessionId).size());
        List<RefreshTokenRecord> records = refreshTokenRepository
                .findAllBySessionIdOrderByCreatedAtAsc(sessionId);
        assertTrue(records.stream().allMatch(record -> record.getRevokedAt() != null));
        assertTrue(records.stream().allMatch(record -> "reuse".equals(record.getRevokeReason())));
    }

    @Test
    void logoutRevokesEveryGenerationAndRepeatedLogoutIsSafe() {
        assertTrue(authService.refresh(originalRefreshToken).isPresent());
        String accessToken = jwtTokenService.createAccessToken(pegawaiId,
                "kasir", sessionId);

        authService.logout(accessToken);
        authService.logout(accessToken);

        List<RefreshTokenRecord> records = refreshTokenRepository
                .findAllBySessionIdOrderByCreatedAtAsc(sessionId);
        assertEquals(2, records.size());
        assertTrue(records.stream().allMatch(record -> record.getRevokedAt() != null));
        assertTrue(records.stream().allMatch(record -> "logout".equals(record.getRevokeReason())));
    }

    private Future<Optional<TokenRefreshResponse>> concurrentRefresh(
            CountDownLatch ready, CountDownLatch start) {
        return refreshExecutor.submit(() -> {
            ready.countDown();
            try {
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Refresh test synchronization timed out.");
                }
                return authService.refresh(originalRefreshToken);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(ex);
            }
        });
    }
}
