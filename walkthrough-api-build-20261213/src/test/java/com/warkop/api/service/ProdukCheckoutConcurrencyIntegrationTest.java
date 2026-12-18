package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.warkop.api.dto.DetailPenjualanRequest;
import com.warkop.api.dto.PenjualanRequest;
import com.warkop.api.dto.PenjualanResponse;
import com.warkop.api.entity.Kategori;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.Produk;
import com.warkop.api.repository.KategoriRepository;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.ProdukRepository;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Multi-threaded checkout tests against the configured MariaDB test database. */
@SpringBootTest
class ProdukCheckoutConcurrencyIntegrationTest {
    private static final int WAIT_SECONDS = 20;

    @DynamicPropertySource
    static void jwtTestKey(DynamicPropertyRegistry registry) {
        registry.add("JWT_SECRET_BASE64",
                () -> Base64.getEncoder().encodeToString(new byte[32]));
    }

    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private PenjualanService penjualanService;
    @Autowired private KategoriRepository kategoriRepository;
    @Autowired private PegawaiRepository pegawaiRepository;
    @Autowired private ProdukRepository produkRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private TransactionTemplate transactionTemplate;
    private Fixture fixture;
    private ExecutorService executor;
    private CountDownLatch startGate;

    @BeforeEach
    void createCommittedFixtures() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        fixture = transactionTemplate.execute(status -> {
            Kategori kategori = new Kategori();
            kategori.setNamaKategori("checkout-concurrency-category-" + UUID.randomUUID());
            kategori = kategoriRepository.saveAndFlush(kategori);

            Pegawai pegawai = new Pegawai();
            pegawai.setNamaPegawai("Checkout Concurrency Fixture");
            pegawai.setUsername("mc_" + UUID.randomUUID().toString().replace("-", ""));
            pegawai.setPasswordHash("test-fixture-hash-not-used");
            pegawai.setPeran("kasir");
            pegawai.setAktif(true);
            pegawai = pegawaiRepository.saveAndFlush(pegawai);

            Produk produkA = product(kategori, "checkout-concurrency-a-" + UUID.randomUUID(), 5);
            Produk produkB = product(kategori, "checkout-concurrency-b-" + UUID.randomUUID(), 5);
            produkA = produkRepository.saveAndFlush(produkA);
            produkB = produkRepository.saveAndFlush(produkB);

            return new Fixture(pegawai.getIdPegawai(), kategori.getIdKategori(),
                    produkA.getIdProduk(), produkB.getIdProduk());
        });
        assertNotNull(fixture, "test fixtures must be committed before workers start");
    }

    @AfterEach
    void stopWorkersAndRemoveOnlyFixtureRows() throws InterruptedException {
        stopWorkers();
        if (fixture == null || transactionTemplate == null) return;

        transactionTemplate.executeWithoutResult(status -> {
            jdbcTemplate.update("""
                    DELETE FROM detail_penjualan
                    WHERE id_penjualan IN (
                        SELECT id_penjualan FROM penjualan WHERE id_pegawai = ?)
                    """, fixture.pegawaiId());
            jdbcTemplate.update("""
                    DELETE FROM pembayaran
                    WHERE id_penjualan IN (
                        SELECT id_penjualan FROM penjualan WHERE id_pegawai = ?)
                    """, fixture.pegawaiId());
            jdbcTemplate.update("DELETE FROM penjualan WHERE id_pegawai = ?", fixture.pegawaiId());
            jdbcTemplate.update("DELETE FROM produk WHERE id_produk IN (?, ?)",
                    fixture.produkAId(), fixture.produkBId());
            jdbcTemplate.update("DELETE FROM kategori WHERE id_kategori = ?", fixture.kategoriId());
            jdbcTemplate.update("DELETE FROM pegawai WHERE id_pegawai = ?", fixture.pegawaiId());
        });
    }

    @Test
    void concurrentMultiProductCheckoutsWithReversedRequestOrderCompleteWithoutDeadlock()
            throws Exception {
        List<CheckoutAttempt> attempts = runTogether(
                checkoutRequest(detail(fixture.produkAId(), 1), detail(fixture.produkBId(), 1)),
                checkoutRequest(detail(fixture.produkBId(), 1), detail(fixture.produkAId(), 1)));

        assertEquals(2, attempts.size());
        assertTrue(attempts.stream().allMatch(attempt -> attempt.response() != null),
                "both reversed-order checkouts should finish successfully");
        assertDatabaseState(2, 4, 2, 3, 3);
        assertEquals(2, count("SELECT COUNT(*) FROM penjualan WHERE id_pegawai = ?"));
        assertEquals(2, count("SELECT COUNT(*) FROM pembayaran b JOIN penjualan p "
                + "ON p.id_penjualan = b.id_penjualan WHERE p.id_pegawai = ?"));
        assertEquals(2, detailCountForProduct(fixture.produkAId()));
        assertEquals(2, detailCountForProduct(fixture.produkBId()));
        assertEquals(2, count("SELECT COUNT(*) FROM penjualan p JOIN pembayaran b "
                + "ON p.id_penjualan = b.id_penjualan WHERE p.id_pegawai = ? "
                + "AND p.total = 24000.00 AND b.jumlah_bayar = 24000.00"));
    }

    @Test
    void concurrentCheckoutsWithLimitedStockAllowOnlyOneSuccessfulSale() throws Exception {
        transactionTemplate.executeWithoutResult(status -> {
            Produk produk = produkRepository.findById(fixture.produkAId()).orElseThrow();
            produk.setStok(1);
            produkRepository.saveAndFlush(produk);
        });

        List<CheckoutAttempt> attempts = runTogether(
                checkoutRequest(detail(fixture.produkAId(), 1)),
                checkoutRequest(detail(fixture.produkAId(), 1)));

        assertEquals(2, attempts.size());
        assertEquals(1, attempts.stream().filter(attempt -> attempt.response() != null).count());
        assertEquals(1, attempts.stream().filter(attempt -> attempt.rejection() != null).count());
        CheckoutAttempt rejected = attempts.stream()
                .filter(attempt -> attempt.rejection() != null).findFirst().orElseThrow();
        assertTrue(rejected.rejection().getMessage().contains("Stok produk"));

        assertDatabaseState(1, 1, 1, 0, 5);
        assertEquals(1, count("SELECT COUNT(*) FROM penjualan WHERE id_pegawai = ?"));
        assertEquals(1, count("SELECT COUNT(*) FROM detail_penjualan d JOIN penjualan p "
                + "ON p.id_penjualan = d.id_penjualan WHERE p.id_pegawai = ?"));
        assertEquals(1, count("SELECT COUNT(*) FROM pembayaran b JOIN penjualan p "
                + "ON p.id_penjualan = b.id_penjualan WHERE p.id_pegawai = ?"));
        assertEquals(1, detailCountForProduct(fixture.produkAId()));
        assertEquals(1, count("SELECT COUNT(*) FROM penjualan p "
                + "JOIN detail_penjualan d ON d.id_penjualan = p.id_penjualan "
                + "JOIN pembayaran b ON b.id_penjualan = p.id_penjualan "
                + "WHERE p.id_pegawai = ? AND p.total = 12000.00 "
                + "AND d.kuantitas = 1 AND d.subtotal = 12000.00 "
                + "AND b.jumlah_bayar = 12000.00"));
    }

    private List<CheckoutAttempt> runTogether(PenjualanRequest first, PenjualanRequest second)
            throws InterruptedException, ExecutionException, TimeoutException {
        executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        startGate = new CountDownLatch(1);
        Future<CheckoutAttempt> firstFuture = executor.submit(() -> checkoutWorker(first, ready));
        Future<CheckoutAttempt> secondFuture = executor.submit(() -> checkoutWorker(second, ready));

        try {
            assertTrue(ready.await(WAIT_SECONDS, TimeUnit.SECONDS),
                    "both checkout workers should reach the start gate");
            startGate.countDown();
            CheckoutAttempt firstAttempt = firstFuture.get(WAIT_SECONDS, TimeUnit.SECONDS);
            CheckoutAttempt secondAttempt = secondFuture.get(WAIT_SECONDS, TimeUnit.SECONDS);
            return List.of(firstAttempt, secondAttempt);
        } finally {
            stopWorkers();
        }
    }

    private CheckoutAttempt checkoutWorker(PenjualanRequest request, CountDownLatch ready) {
        ready.countDown();
        try {
            if (!startGate.await(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Checkout concurrency start timed out.");
            }
            // Each thread starts its own transaction. The injected service is the
            // Spring proxy, so its @Transactional boundary is also exercised.
            PenjualanResponse response = transactionTemplate.execute(status ->
                    penjualanService.tambahPenjualan(request, fixture.pegawaiId()));
            return new CheckoutAttempt(response, null);
        } catch (IllegalArgumentException businessRejection) {
            return new CheckoutAttempt(null, businessRejection);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Checkout worker was interrupted.", interrupted);
        }
    }

    private void stopWorkers() throws InterruptedException {
        if (startGate != null) startGate.countDown();
        if (executor == null) return;

        executor.shutdown();
        if (!executor.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS)) {
            executor.shutdownNow();
            if (!executor.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException(
                        "Checkout workers did not stop; fixture cleanup must not race them.");
            }
        }
        executor = null;
        startGate = null;
    }

    private void assertDatabaseState(int sales, int details, int payments,
            int stockA, int stockB) {
        assertEquals(sales, count("SELECT COUNT(*) FROM penjualan WHERE id_pegawai = ?"));
        assertEquals(details, count("SELECT COUNT(*) FROM detail_penjualan d JOIN penjualan p "
                + "ON p.id_penjualan = d.id_penjualan WHERE p.id_pegawai = ?"));
        assertEquals(payments, count("SELECT COUNT(*) FROM pembayaran b JOIN penjualan p "
                + "ON p.id_penjualan = b.id_penjualan WHERE p.id_pegawai = ?"));
        assertEquals(stockA, stock(fixture.produkAId()));
        assertEquals(stockB, stock(fixture.produkBId()));
        assertTrue(stock(fixture.produkAId()) >= 0 && stock(fixture.produkBId()) >= 0,
                "fixture stock must never become negative");
    }

    private long count(String sql) {
        return jdbcTemplate.queryForObject(sql, Long.class, fixture.pegawaiId());
    }

    private long detailCountForProduct(Integer productId) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM detail_penjualan d
                JOIN penjualan p ON p.id_penjualan = d.id_penjualan
                WHERE p.id_pegawai = ? AND d.id_produk = ?
                """, Long.class, fixture.pegawaiId(), productId);
    }

    private int stock(Integer productId) {
        return produkRepository.findById(productId).orElseThrow().getStok();
    }

    private PenjualanRequest checkoutRequest(DetailPenjualanRequest... details) {
        PenjualanRequest request = new PenjualanRequest();
        request.setIdPegawai(fixture.pegawaiId());
        request.setMetode("Tunai");
        request.setDetail(List.of(details));
        return request;
    }

    private static DetailPenjualanRequest detail(Integer productId, int quantity) {
        DetailPenjualanRequest request = new DetailPenjualanRequest();
        request.setIdProduk(productId);
        request.setKuantitas(quantity);
        return request;
    }

    private static Produk product(Kategori kategori, String name, int stock) {
        Produk produk = new Produk();
        produk.setKategori(kategori);
        produk.setNamaProduk(name);
        produk.setHarga(new BigDecimal("12000.00"));
        produk.setStok(stock);
        produk.setAktif(true);
        return produk;
    }

    private record Fixture(Integer pegawaiId, Integer kategoriId,
            Integer produkAId, Integer produkBId) {}

    private record CheckoutAttempt(PenjualanResponse response,
            IllegalArgumentException rejection) {}
}
