package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

import com.warkop.api.dto.DetailPenjualanRequest;
import com.warkop.api.dto.PenjualanRequest;
import com.warkop.api.entity.Kategori;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.Pembayaran;
import com.warkop.api.entity.Penjualan;
import com.warkop.api.entity.Produk;
import com.warkop.api.repository.KategoriRepository;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.PembayaranRepository;
import com.warkop.api.repository.PenjualanRepository;
import com.warkop.api.repository.ProdukRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Verifies checkout rollback against the configured test MariaDB. This class is
 * intentionally not @Transactional: assertions run after the service proxy has
 * completed commit/rollback, and fixture setup is committed independently.
 */
@SpringBootTest
class PenjualanCheckoutRollbackIntegrationTest {

    @DynamicPropertySource
    static void jwtTestKey(DynamicPropertyRegistry registry) {
        registry.add("JWT_SECRET_BASE64",
                () -> Base64.getEncoder().encodeToString(new byte[32]));
    }

    @Autowired private PenjualanService penjualanService;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private KategoriRepository kategoriRepository;
    @Autowired private PegawaiRepository pegawaiRepository;
    @Autowired private ProdukRepository produkRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @PersistenceContext private EntityManager entityManager;

    // Isolate the payment persistence failure while retaining the real checkout
    // service transaction and flushing all earlier writes to MariaDB first.
    @MockitoBean private PembayaranRepository pembayaranRepository;
    @MockitoSpyBean private PenjualanRepository penjualanRepository;

    private TransactionTemplate transactionTemplate;
    private Fixture fixture;
    private Snapshot baseline;

    @BeforeEach
    void createCommittedFixtures() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        fixture = transactionTemplate.execute(status -> {
            Kategori kategori = new Kategori();
            kategori.setNamaKategori("rollback-kategori-" + UUID.randomUUID());
            kategori = kategoriRepository.saveAndFlush(kategori);

            Pegawai pegawai = new Pegawai();
            pegawai.setNamaPegawai("Checkout Rollback Fixture");
            pegawai.setUsername("checkout_rb_" + UUID.randomUUID().toString().replace("-", ""));
            pegawai.setPasswordHash("test-fixture-hash-not-used");
            pegawai.setPeran("kasir");
            pegawai.setAktif(true);
            pegawai = pegawaiRepository.saveAndFlush(pegawai);

            Produk produkPertama = product(kategori, "rollback-product-a-" + UUID.randomUUID(), 3);
            Produk produkKedua = product(kategori, "rollback-product-b-" + UUID.randomUUID(), 8);
            produkPertama = produkRepository.saveAndFlush(produkPertama);
            produkKedua = produkRepository.saveAndFlush(produkKedua);

            return new Fixture(pegawai.getIdPegawai(), kategori.getIdKategori(),
                    produkPertama.getIdProduk(), produkKedua.getIdProduk());
        });
        baseline = snapshot();
    }

    @AfterEach
    void removeOnlyFixtureRows() {
        if (fixture == null || transactionTemplate == null) return;
        transactionTemplate.executeWithoutResult(status -> {
            jdbcTemplate.update("""
                    DELETE FROM detail_penjualan
                    WHERE id_penjualan IN (SELECT id_penjualan FROM penjualan WHERE id_pegawai = ?)
                    """, fixture.pegawaiId());
            jdbcTemplate.update("""
                    DELETE FROM pembayaran
                    WHERE id_penjualan IN (SELECT id_penjualan FROM penjualan WHERE id_pegawai = ?)
                    """, fixture.pegawaiId());
            jdbcTemplate.update("DELETE FROM penjualan WHERE id_pegawai = ?", fixture.pegawaiId());
            jdbcTemplate.update("DELETE FROM produk WHERE id_produk IN (?, ?)",
                    fixture.produkPertamaId(), fixture.produkKeduaId());
            jdbcTemplate.update("DELETE FROM kategori WHERE id_kategori = ?", fixture.kategoriId());
            jdbcTemplate.update("DELETE FROM pegawai WHERE id_pegawai = ?", fixture.pegawaiId());
        });
    }

    @Test
    void insufficientStockRollsBackStockAndAllTransactionRows() {
        assertThrows(IllegalArgumentException.class, () -> penjualanService.tambahPenjualan(
                request(detail(fixture.produkPertamaId(), 4)), fixture.pegawaiId()));

        assertDatabaseStateMatchesBaseline();
    }

    @Test
    void missingProductRollsBackTheInitialSaleAndLeavesNoDetailsOrPayment() {
        int missingProductId = missingProductId();
        assertThrows(IllegalArgumentException.class, () -> penjualanService.tambahPenjualan(
                request(detail(missingProductId, 1)), fixture.pegawaiId()));

        assertDatabaseStateMatchesBaseline();
    }

    @Test
    void invalidDetailAfterInitialSaleSaveRollsBackTheSale() {
        doAnswer(invocation -> {
            Penjualan saved = invocation.getArgument(0);
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive(),
                    "initial sale save must run inside the checkout transaction");
            entityManager.persist(saved);
            entityManager.flush();
            return saved;
        }).when(penjualanRepository).save(any(Penjualan.class));

        DetailPenjualanRequest invalid = new DetailPenjualanRequest();
        invalid.setIdProduk(fixture.produkPertamaId());
        invalid.setKuantitas(0);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> penjualanService.tambahPenjualan(request(invalid), fixture.pegawaiId()));
        assertEquals("Data produk atau kuantitas tidak valid.", exception.getMessage());

        // save() was intercepted and its entity explicitly persisted and flushed
        // in the real service transaction before production detail validation ran.
        verify(penjualanRepository).save(any(Penjualan.class));
        assertDatabaseStateMatchesBaseline();
    }

    @Test
    void paymentSaveFailureAfterDatabaseFlushRollsBackSaleDetailsAndStock() {
        doAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive(),
                    "payment failure must occur inside the checkout transaction");
            entityManager.flush();
            throw new IllegalStateException("simulated payment persistence failure");
        }).when(pembayaranRepository).save(any(Pembayaran.class));

        assertThrows(IllegalStateException.class, () -> penjualanService.tambahPenjualan(
                request(detail(fixture.produkPertamaId(), 1)), fixture.pegawaiId()));

        verify(pembayaranRepository).save(any(Pembayaran.class));
        assertDatabaseStateMatchesBaseline();
    }

    @Test
    void insufficientStockOnLaterDetailRollsBackEarlierStockDecrement() {
        assertThrows(IllegalArgumentException.class, () -> penjualanService.tambahPenjualan(
                request(detail(fixture.produkPertamaId(), 2),
                        detail(fixture.produkKeduaId(), 9)), fixture.pegawaiId()));

        assertDatabaseStateMatchesBaseline();
    }

    private void assertDatabaseStateMatchesBaseline() {
        assertEquals(baseline, snapshot(),
                "failed checkout must leave transaction counts and both stock values unchanged");
    }

    private Snapshot snapshot() {
        long sales = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM penjualan WHERE id_pegawai = ?", Long.class,
                fixture.pegawaiId());
        long details = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM detail_penjualan d
                JOIN penjualan p ON p.id_penjualan = d.id_penjualan
                WHERE p.id_pegawai = ?
                """, Long.class, fixture.pegawaiId());
        long payments = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM pembayaran b
                JOIN penjualan p ON p.id_penjualan = b.id_penjualan
                WHERE p.id_pegawai = ?
                """, Long.class, fixture.pegawaiId());
        int stockPertama = produkRepository.findById(fixture.produkPertamaId())
                .orElseThrow().getStok();
        int stockKedua = produkRepository.findById(fixture.produkKeduaId())
                .orElseThrow().getStok();
        return new Snapshot(sales, details, payments, stockPertama, stockKedua);
    }

    private int missingProductId() {
        int candidate = Integer.MAX_VALUE;
        while (produkRepository.existsById(candidate)) candidate--;
        return candidate;
    }

    private static Produk product(Kategori kategori, String nama, int stok) {
        Produk produk = new Produk();
        produk.setKategori(kategori);
        produk.setNamaProduk(nama);
        produk.setHarga(new BigDecimal("12000.00"));
        produk.setStok(stok);
        produk.setAktif(true);
        return produk;
    }

    private PenjualanRequest request(DetailPenjualanRequest... details) {
        PenjualanRequest request = new PenjualanRequest();
        request.setIdPegawai(fixture.pegawaiId());
        request.setMetode("Tunai");
        request.setDetail(List.of(details));
        return request;
    }

    private static DetailPenjualanRequest detail(Integer productId, Integer quantity) {
        DetailPenjualanRequest detail = new DetailPenjualanRequest();
        detail.setIdProduk(productId);
        detail.setKuantitas(quantity);
        return detail;
    }

    private record Fixture(Integer pegawaiId, Integer kategoriId,
            Integer produkPertamaId, Integer produkKeduaId) {}

    private record Snapshot(long sales, long details, long payments,
            int stockPertama, int stockKedua) {}
}
