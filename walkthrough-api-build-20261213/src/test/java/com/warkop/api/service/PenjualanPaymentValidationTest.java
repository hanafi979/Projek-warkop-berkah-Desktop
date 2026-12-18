package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.warkop.api.dto.PenjualanRequest;
import com.warkop.api.repository.DetailPenjualanRepository;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.PembayaranRepository;
import com.warkop.api.repository.PenjualanRepository;
import com.warkop.api.repository.ProdukRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PenjualanPaymentValidationTest {

    private PenjualanRepository penjualanRepository;
    private DetailPenjualanRepository detailRepository;
    private PembayaranRepository pembayaranRepository;
    private PegawaiRepository pegawaiRepository;
    private ProdukRepository produkRepository;
    private PenjualanService service;

    @BeforeEach
    void setUp() {
        penjualanRepository = mock(PenjualanRepository.class);
        detailRepository = mock(DetailPenjualanRepository.class);
        pembayaranRepository = mock(PembayaranRepository.class);
        pegawaiRepository = mock(PegawaiRepository.class);
        produkRepository = mock(ProdukRepository.class);
        service = new PenjualanService(penjualanRepository, detailRepository,
                pembayaranRepository, pegawaiRepository, produkRepository);
    }

    @Test
    void legacyCheckoutRejectsNullRequest() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.tambahPenjualan(null, 1));
        assertEquals("Data penjualan wajib diisi.", error.getMessage());
        verifyNoInteractions(penjualanRepository, detailRepository, pembayaranRepository,
                pegawaiRepository, produkRepository);
    }

    @Test
    void directCheckoutRejectsBlankPaymentMethod() {
        PenjualanRequest request = new PenjualanRequest();
        request.setMetode("  ");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.tambahPenjualan(request, 1));
        assertEquals("Metode pembayaran wajib diisi.", error.getMessage());
        verifyNoInteractions(penjualanRepository, detailRepository, pembayaranRepository,
                pegawaiRepository, produkRepository);
    }

    @Test
    void directCheckoutRejectsMethodsOtherThanCashOrManualQris() {
        PenjualanRequest request = new PenjualanRequest();
        request.setMetode("Transfer");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.tambahPenjualan(request, 1));
        assertEquals("Metode pembayaran tidak valid. Gunakan Tunai atau QRIS.", error.getMessage());
        verifyNoInteractions(penjualanRepository, detailRepository, pembayaranRepository,
                pegawaiRepository, produkRepository);
    }
}
