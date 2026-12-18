package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.warkop.api.dto.DetailPenjualanRequest;
import com.warkop.api.dto.PenjualanRequest;
import com.warkop.api.dto.ProdukRequest;
import com.warkop.api.entity.Kategori;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.Produk;
import com.warkop.api.repository.KategoriRepository;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.ProdukRepository;
import java.math.BigDecimal;
import java.util.Base64;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Verifies that product updates and checkout serialize on the product row. */
@SpringBootTest
class ProdukCheckoutLockIntegrationTest {

    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private ProdukService produkService;
    @Autowired private PenjualanService penjualanService;
    @Autowired private KategoriRepository kategoriRepository;
    @Autowired private PegawaiRepository pegawaiRepository;
    @Autowired private ProdukRepository produkRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private TransactionTemplate transactionTemplate;
    private Fixture fixture;

    @DynamicPropertySource
    static void jwtTestKey(DynamicPropertyRegistry registry) {
        registry.add("JWT_SECRET_BASE64",
                () -> Base64.getEncoder().encodeToString(new byte[32]));
    }

    @BeforeEach
    void createCommittedFixtures() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        fixture = transactionTemplate.execute(status -> {
            Kategori kategori = new Kategori();
            kategori.setNamaKategori("lock-test-category-" + UUID.randomUUID());
            kategori = kategoriRepository.saveAndFlush(kategori);

            Pegawai pegawai = new Pegawai();
            pegawai.setNamaPegawai("Lock Test Employee");
            pegawai.setUsername("lock-test-" + UUID.randomUUID());
            pegawai.setPasswordHash("test-fixture-hash-not-used");
            pegawai.setPeran("kasir");
            pegawai.setAktif(true);
            pegawai = pegawaiRepository.saveAndFlush(pegawai);

            Produk produk = new Produk();
            produk.setKategori(kategori);
            produk.setNamaProduk("lock-test-product-" + UUID.randomUUID());
            produk.setHarga(new BigDecimal("12000.00"));
            produk.setStok(5);
            produk.setAktif(true);
            produk = produkRepository.saveAndFlush(produk);

            return new Fixture(pegawai.getIdPegawai(), kategori.getIdKategori(),
                    produk.getIdProduk(), produk.getNamaProduk());
        });
        assertNotNull(fixture);
    }

    @AfterEach
    void removeOnlyCommittedFixtures() {
        if (fixture == null || transactionTemplate == null) {
            return;
        }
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
            jdbcTemplate.update("DELETE FROM produk WHERE id_produk = ?", fixture.produkId());
            jdbcTemplate.update("DELETE FROM kategori WHERE id_kategori = ?", fixture.kategoriId());
            jdbcTemplate.update("DELETE FROM pegawai WHERE id_pegawai = ?", fixture.pegawaiId());
        });
    }

    @Test
    void checkoutWaitsForProductUpdateLockAndAppliesItsStockDecrementAfterward() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch updateHasProductLock = new CountDownLatch(1);
        CountDownLatch releaseUpdate = new CountDownLatch(1);
        CountDownLatch checkoutStarted = new CountDownLatch(1);
        Future<?> updateFuture = null;
        Future<?> checkoutFuture = null;

        try {
            updateFuture = executor.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                produkService.updateProduk(fixture.produkId(), updateRequest(10));
                updateHasProductLock.countDown();
                await(releaseUpdate);
            }));
            assertTrue(updateHasProductLock.await(5, TimeUnit.SECONDS),
                    "product update should reach its locked section");

            checkoutFuture = executor.submit(() -> {
                checkoutStarted.countDown();
                transactionTemplate.executeWithoutResult(status ->
                        penjualanService.tambahPenjualan(
                                checkoutRequest(fixture.produkId()), fixture.pegawaiId()));
            });
            assertTrue(checkoutStarted.await(5, TimeUnit.SECONDS));
            Thread.sleep(300);
            assertFalse(checkoutFuture.isDone(),
                    "checkout must wait while updateProduk holds the product row lock");

            releaseUpdate.countDown();
            updateFuture.get(10, TimeUnit.SECONDS);
            checkoutFuture.get(10, TimeUnit.SECONDS);

            Integer finalStock = produkRepository.findById(fixture.produkId())
                    .orElseThrow().getStok();
            assertEquals(9, finalStock,
                    "checkout must decrement the stock value committed by the update");
        } finally {
            releaseUpdate.countDown();
            if (updateFuture != null) {
                updateFuture.get(10, TimeUnit.SECONDS);
            }
            if (checkoutFuture != null) {
                checkoutFuture.get(10, TimeUnit.SECONDS);
            }
            executor.shutdown();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS),
                    "concurrent test workers should finish");
        }
    }

    private ProdukRequest updateRequest(int stock) {
        ProdukRequest request = new ProdukRequest();
        request.setIdKategori(fixture.kategoriId());
        request.setNamaProduk(fixture.namaProduk());
        request.setHarga(new BigDecimal("12000.00"));
        request.setStok(stock);
        request.setAktif(true);
        return request;
    }

    private PenjualanRequest checkoutRequest(Integer productId) {
        DetailPenjualanRequest detail = new DetailPenjualanRequest();
        detail.setIdProduk(productId);
        detail.setKuantitas(1);

        PenjualanRequest request = new PenjualanRequest();
        request.setIdPegawai(fixture.pegawaiId());
        request.setMetode("Tunai");
        request.setDetail(java.util.List.of(detail));
        return request;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to release product update transaction.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Product update test worker was interrupted.", ex);
        }
    }

    private record Fixture(Integer pegawaiId, Integer kategoriId, Integer produkId,
            String namaProduk) {
    }
}
