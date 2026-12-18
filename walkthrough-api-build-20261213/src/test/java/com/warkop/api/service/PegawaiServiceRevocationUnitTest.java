package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.warkop.api.dto.PegawaiRequest;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.RefreshTokenRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;

class PegawaiServiceRevocationUnitTest {

    @Test
    void nameOrPhoneOnlyUpdateDoesNotRevokeSessions() {
        for (boolean changePhone : new boolean[]{false, true}) {
            PegawaiRepository employees = Mockito.mock(PegawaiRepository.class);
            RefreshTokenRepository tokens = Mockito.mock(RefreshTokenRepository.class);
            Pegawai employee = existingEmployee();
            when(employees.findById(10)).thenReturn(Optional.of(employee));
            when(employees.existsByUsername("kasir10")).thenReturn(false);
            when(employees.save(any(Pegawai.class))).thenAnswer(invocation -> invocation.getArgument(0));
            PegawaiRequest request = request();
            if (changePhone) {
                request.setNamaPegawai("Pegawai Lama");
                request.setTelepon("081234567890");
            } else {
                request.setNamaPegawai("Nama Baru");
            }

            new PegawaiService(employees, tokens).updatePegawai(10, request);

            verify(tokens, never()).revokeAllByPegawaiId(
                    any(), any(LocalDateTime.class), any());
        }
    }

    @Test
    void multipleSensitiveChangesRevokeOnceAndCreateDoesNotRevoke() {
        PegawaiRepository employees = Mockito.mock(PegawaiRepository.class);
        RefreshTokenRepository tokens = Mockito.mock(RefreshTokenRepository.class);
        Pegawai employee = existingEmployee();
        when(employees.findById(10)).thenReturn(Optional.of(employee));
        when(employees.existsByUsername("kasir10")).thenReturn(false);
        when(employees.save(any(Pegawai.class))).thenAnswer(invocation -> invocation.getArgument(0));
        PegawaiRequest update = request();
        update.setPassword("password baru");
        update.setPeran("admin");
        update.setAktif(false);

        PegawaiService service = new PegawaiService(employees, tokens);
        service.updatePegawai(10, update);

        verify(tokens, times(1)).revokeAllByPegawaiId(
                Mockito.eq(10), any(LocalDateTime.class), Mockito.eq("akun_diubah"));

        when(employees.existsByUsername("kasir-baru")).thenReturn(false);
        PegawaiRequest create = request();
        create.setUsername("kasir-baru");
        create.setPassword("password create");
        service.tambahPegawai(create);
        verify(tokens, times(1)).revokeAllByPegawaiId(
                Mockito.eq(10), any(LocalDateTime.class), Mockito.eq("akun_diubah"));
    }

    @Test
    void deleteRevokesBeforeDeletingEmployee() {
        PegawaiRepository employees = Mockito.mock(PegawaiRepository.class);
        RefreshTokenRepository tokens = Mockito.mock(RefreshTokenRepository.class);
        Pegawai employee = existingEmployee();
        when(employees.findById(10)).thenReturn(Optional.of(employee));

        new PegawaiService(employees, tokens).hapusPegawai(10);

        InOrder order = inOrder(tokens, employees);
        order.verify(tokens).revokeAllByPegawaiId(
                Mockito.eq(10), any(LocalDateTime.class), Mockito.eq("pegawai_dihapus"));
        order.verify(employees).delete(employee);
    }

    @Test
    void invalidUpdateDoesNotRevokeSessions() {
        PegawaiRepository employees = Mockito.mock(PegawaiRepository.class);
        RefreshTokenRepository tokens = Mockito.mock(RefreshTokenRepository.class);
        PegawaiRequest invalid = request();
        invalid.setNamaPegawai(" ");

        assertThrows(IllegalArgumentException.class,
                () -> new PegawaiService(employees, tokens).updatePegawai(10, invalid));
        verify(tokens, never()).revokeAllByPegawaiId(
                any(), any(LocalDateTime.class), any());
    }

    private Pegawai existingEmployee() {
        Pegawai employee = new Pegawai();
        employee.setIdPegawai(10);
        employee.setNamaPegawai("Pegawai Lama");
        employee.setUsername("kasir10");
        employee.setPasswordHash("hash-existing");
        employee.setPeran("kasir");
        employee.setTelepon("0800000000");
        employee.setAktif(true);
        return employee;
    }

    private PegawaiRequest request() {
        PegawaiRequest request = new PegawaiRequest();
        request.setNamaPegawai("Pegawai Lama");
        request.setUsername("kasir10");
        request.setPeran("kasir");
        request.setTelepon("0800000000");
        request.setAktif(true);
        return request;
    }
}
