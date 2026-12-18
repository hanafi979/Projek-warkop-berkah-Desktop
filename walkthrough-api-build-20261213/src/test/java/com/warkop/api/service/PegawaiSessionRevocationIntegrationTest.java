package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.warkop.api.dto.PegawaiRequest;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.RefreshTokenRecord;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.RefreshTokenRepository;
import java.security.SecureRandom;
import java.sql.PreparedStatement;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Database integration tests; use temporary employees and token sessions only. */
@SpringBootTest
class PegawaiSessionRevocationIntegrationTest {

    @Autowired private PegawaiService pegawaiService;
    @MockitoSpyBean private PegawaiRepository pegawaiRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private final SecureRandom random = new SecureRandom();
    private Integer subjectEmployeeId;
    private Integer otherEmployeeId;
    private List<byte[]> subjectSessions;

    @BeforeEach
    void createTemporaryEmployeesAndTokenGenerations() {
        subjectSessions = new ArrayList<>();
        Pegawai subject = pegawaiRepository.saveAndFlush(
                temporaryEmployee("target-" + UUID.randomUUID()));
        Pegawai other = pegawaiRepository.saveAndFlush(
                temporaryEmployee("other-" + UUID.randomUUID()));
        subjectEmployeeId = subject.getIdPegawai();
        otherEmployeeId = other.getIdPegawai();
        createTokenGenerations(subject, subjectSessions);
        createTokenGenerations(other, new ArrayList<>());
    }

    @AfterEach
    void removeTemporaryRows() {
        deleteEmployeeData(subjectEmployeeId);
        deleteEmployeeData(otherEmployeeId);
    }

    @Test
    void nameOnlyUpdateKeepsSessionsUsable() {
        PegawaiRequest request = requestForSubject();
        request.setNamaPegawai("Nama Diperbarui");

        pegawaiService.updatePegawai(subjectEmployeeId, request);

        assertEquals(0, revokedCount(subjectEmployeeId));
        assertEquals(4, tokenCount(subjectEmployeeId));
    }

    @Test
    void phoneOnlyUpdateKeepsSessionsUsable() {
        PegawaiRequest request = requestForSubject();
        request.setTelepon("081234567890");

        pegawaiService.updatePegawai(subjectEmployeeId, request);

        assertEquals(0, revokedCount(subjectEmployeeId));
        assertEquals(4, tokenCount(subjectEmployeeId));
    }

    @Test
    void passwordChangeRevokesEveryGenerationInEverySessionOnlyForTargetEmployee() {
        PegawaiRequest request = requestForSubject();
        request.setPassword("password-baru-untuk-uji");

        pegawaiService.updatePegawai(subjectEmployeeId, request);

        assertAllSubjectTokensRevoked();
        assertEquals(0, revokedCount(otherEmployeeId));
    }

    @Test
    void roleChangeRevokesAllSessions() {
        PegawaiRequest request = requestForSubject();
        request.setPeran("admin");

        pegawaiService.updatePegawai(subjectEmployeeId, request);

        assertAllSubjectTokensRevoked();
    }

    @Test
    void deactivationRevokesAllSessions() {
        PegawaiRequest request = requestForSubject();
        request.setAktif(false);

        pegawaiService.updatePegawai(subjectEmployeeId, request);

        assertAllSubjectTokensRevoked();
    }

    @Test
    void deletionRemovesAllRelatedRefreshRowsAndPreservesOtherEmployee() {
        pegawaiService.hapusPegawai(subjectEmployeeId);

        assertEquals(0, tokenCount(subjectEmployeeId));
        assertFalse(pegawaiRepository.existsById(subjectEmployeeId));
        assertEquals(4, tokenCount(otherEmployeeId));
        assertEquals(0, revokedCount(otherEmployeeId));
    }

    @Test
    void failedEmployeeUpdateRollsBackBulkRevocation() {
        PegawaiRequest request = requestForSubject();
        request.setPeran("admin");
        doThrow(new DataIntegrityViolationException("forced test failure"))
                .when(pegawaiRepository).save(any(Pegawai.class));

        assertThrows(DataIntegrityViolationException.class,
                () -> pegawaiService.updatePegawai(subjectEmployeeId, request));

        assertEquals(0, revokedCount(subjectEmployeeId));
        assertEquals(4, tokenCount(subjectEmployeeId));
        assertEquals("kasir", jdbcTemplate.queryForObject(
                "SELECT peran FROM pegawai WHERE id_pegawai = ?", String.class,
                subjectEmployeeId));
    }

    private Pegawai temporaryEmployee(String username) {
        Pegawai pegawai = new Pegawai();
        pegawai.setNamaPegawai("Pegawai Integration");
        pegawai.setUsername(username);
        pegawai.setPasswordHash("test-only-hash");
        pegawai.setPeran("kasir");
        pegawai.setTelepon(null);
        pegawai.setAktif(true);
        return pegawai;
    }

    private void createTokenGenerations(Pegawai pegawai, List<byte[]> sessions) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        for (int session = 0; session < 2; session++) {
            byte[] sessionId = new byte[16];
            random.nextBytes(sessionId);
            if (pegawai.getIdPegawai().equals(subjectEmployeeId)) {
                sessions.add(sessionId);
            }
            for (int generation = 0; generation < 2; generation++) {
                byte[] tokenHash = new byte[32];
                random.nextBytes(tokenHash);
                RefreshTokenRecord record = new RefreshTokenRecord();
                record.setSessionId(sessionId);
                record.setPegawai(pegawai);
                record.setTokenHash(tokenHash);
                record.setCreatedAt(now.plusNanos(session * 2L + generation));
                record.setExpiresAt(now.plusDays(30));
                refreshTokenRepository.saveAndFlush(record);
            }
        }
    }

    private PegawaiRequest requestForSubject() {
        Pegawai employee = pegawaiRepository.findById(subjectEmployeeId).orElseThrow();
        PegawaiRequest request = new PegawaiRequest();
        request.setNamaPegawai(employee.getNamaPegawai());
        request.setUsername(employee.getUsername());
        request.setPeran(employee.getPeran());
        request.setTelepon(employee.getTelepon());
        request.setAktif(employee.getAktif());
        return request;
    }

    private void assertAllSubjectTokensRevoked() {
        assertEquals(4, tokenCount(subjectEmployeeId));
        assertEquals(4, revokedCount(subjectEmployeeId));
        assertEquals(4, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_token_session "
                        + "WHERE id_pegawai = ? AND revoke_reason = 'akun_diubah'",
                Integer.class, subjectEmployeeId));
        for (byte[] sessionId : subjectSessions) {
            assertEquals(2, refreshTokenRepository
                    .findAllBySessionIdOrderByCreatedAtAsc(sessionId).stream()
                    .filter(record -> record.getRevokedAt() != null).count());
        }
    }

    private int tokenCount(Integer idPegawai) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_token_session WHERE id_pegawai = ?",
                Integer.class, idPegawai);
    }

    private int revokedCount(Integer idPegawai) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_token_session "
                        + "WHERE id_pegawai = ? AND revoked_at IS NOT NULL",
                Integer.class, idPegawai);
    }

    private void deleteEmployeeData(Integer idPegawai) {
        if (idPegawai == null) {
            return;
        }
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM refresh_token_session WHERE id_pegawai = ?");
            statement.setInt(1, idPegawai);
            return statement;
        });
        jdbcTemplate.update("DELETE FROM pegawai WHERE id_pegawai = ?", idPegawai);
    }
}
