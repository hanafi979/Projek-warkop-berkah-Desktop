package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import com.warkop.api.dto.DetailPenjualanRequest;
import com.warkop.api.dto.PenjualanRequest;
import com.warkop.api.dto.PenjualanResponse;
import com.warkop.api.entity.Kategori;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.Pembayaran;
import com.warkop.api.entity.Produk;
import com.warkop.api.repository.KategoriRepository;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.PembayaranRepository;
import com.warkop.api.repository.ProdukRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Forces a payment row to flush, then fails inside the proxied transaction. */
@SpringBootTest
class PenjualanPaymentRollbackIntegrationTest {

    @DynamicPropertySource
    static void jwtTestKey(DynamicPropertyRegistry registry) {
        registry.add("JWT_SECRET_BASE64", () -> Base64.getEncoder().encodeToString(new byte[32]));
    }

    @Autowired private Environment environment;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private PenjualanService penjualanService;
    @Autowired private KategoriRepository kategoriRepository;
    @Autowired private PegawaiRepository pegawaiRepository;
    @Autowired private ProdukRepository produkRepository;
    @PersistenceContext private EntityManager entityManager;
    @MockitoBean private PembayaranRepository pembayaranRepository;

    private TransactionTemplate tx;
    private Fixture fixture;

    @BeforeEach
    void createFixture() {
        assertTrue(environment.getProperty("spring.datasource.url", "")
                .contains("/sistem_informasi_warkop_test"));
        assertEquals("sistem_informasi_warkop_test",
                jdbc.queryForObject("SELECT DATABASE()", String.class));
        assertEquals("none", environment.getProperty("spring.jpa.hibernate.ddl-auto"));
        tx = new TransactionTemplate(transactionManager);
        fixture = tx.execute(status -> {
            String unique = UUID.randomUUID().toString().replace("-", "");
            Kategori category = new Kategori();
            category.setNamaKategori("pay-rb-cat-" + unique);
            category = kategoriRepository.saveAndFlush(category);
            Pegawai employee = new Pegawai();
            employee.setNamaPegawai("Payment Rollback Fixture");
            employee.setUsername("pay_rb_" + unique);
            employee.setPasswordHash("test-fixture-hash-not-used");
            employee.setPeran("kasir");
            employee.setAktif(true);
            employee = pegawaiRepository.saveAndFlush(employee);
            Produk product = new Produk();
            product.setKategori(category);
            product.setNamaProduk("pay-rb-product-" + unique);
            product.setHarga(new BigDecimal("12000.00"));
            product.setStok(6);
            product.setAktif(true);
            product = produkRepository.saveAndFlush(product);
            return new Fixture(employee.getIdPegawai(), category.getIdKategori(), product.getIdProduk());
        });
        when(pembayaranRepository.findByPenjualanIdPenjualan(any(Long.class)))
                .thenReturn(Optional.empty());
    }

    @AfterEach
    void cleanupFixture() {
        if (fixture == null || tx == null) return;
        tx.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM detail_penjualan WHERE id_penjualan IN "
                    + "(SELECT id_penjualan FROM penjualan WHERE id_pegawai = ?)", fixture.employeeId());
            jdbc.update("DELETE FROM pembayaran WHERE id_penjualan IN "
                    + "(SELECT id_penjualan FROM penjualan WHERE id_pegawai = ?)", fixture.employeeId());
            jdbc.update("DELETE FROM penjualan WHERE id_pegawai = ?", fixture.employeeId());
            jdbc.update("DELETE FROM produk WHERE id_produk = ?", fixture.productId());
            jdbc.update("DELETE FROM kategori WHERE id_kategori = ?", fixture.categoryId());
            jdbc.update("DELETE FROM pegawai WHERE id_pegawai = ?", fixture.employeeId());
        });
    }

    @Test
    void paymentFailureAfterFlushRollsBackPaymentAndStatusButKeepsReservedStock() {
        PenjualanResponse pending = penjualanService.buatPesananMenungguPembayaran(
                request(fixture.productId()), fixture.employeeId());
        assertEquals(5, stock());
        doAnswer(invocation -> {
            assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager
                    .isActualTransactionActive());
            Pembayaran payment = invocation.getArgument(0);
            entityManager.persist(payment);
            entityManager.flush();
            throw new IllegalStateException("simulated payment persistence failure");
        }).when(pembayaranRepository).save(any(Pembayaran.class));

        assertThrows(IllegalStateException.class, () -> penjualanService.konfirmasiPembayaran(
                pending.getIdPenjualan(), "Tunai", fixture.employeeId()));

        assertEquals("menunggu_pembayaran",
                jdbc.queryForObject("SELECT status FROM penjualan WHERE id_penjualan = ?",
                        String.class, pending.getIdPenjualan()));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM pembayaran WHERE id_penjualan = ?",
                Integer.class, pending.getIdPenjualan()));
        assertEquals(5, stock(), "the order-time stock decrement remains, but confirmation changes roll back");
    }

    private int stock() {
        return jdbc.queryForObject("SELECT stok FROM produk WHERE id_produk = ?", Integer.class,
                fixture.productId());
    }

    private static PenjualanRequest request(Integer productId) {
        DetailPenjualanRequest detail = new DetailPenjualanRequest();
        detail.setIdProduk(productId);
        detail.setKuantitas(1);
        PenjualanRequest request = new PenjualanRequest();
        request.setDetail(List.of(detail));
        return request;
    }

    private record Fixture(Integer employeeId, Integer categoryId, Integer productId) {}
}
