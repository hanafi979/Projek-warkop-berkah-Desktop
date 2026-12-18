package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.*;

import com.warkop.api.dto.DetailPenjualanRequest;
import com.warkop.api.dto.PenjualanRequest;
import com.warkop.api.dto.PenjualanResponse;
import com.warkop.api.entity.Kategori;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.Produk;
import com.warkop.api.exception.StatusTransaksiTidakValidException;
import com.warkop.api.repository.KategoriRepository;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.PenjualanRepository;
import com.warkop.api.repository.ProdukRepository;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.List;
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
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Transaction lifecycle integration tests; fixtures are committed before each operation. */
@SpringBootTest
class PenjualanPaymentLifecycleIntegrationTest {

    @DynamicPropertySource
    static void jwtTestKey(DynamicPropertyRegistry registry) {
        registry.add("JWT_SECRET_BASE64", () -> Base64.getEncoder().encodeToString(new byte[32]));
    }

    @Autowired private Environment environment;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private PenjualanService penjualanService;
    @Autowired private DashboardService dashboardService;
    @Autowired private PenjualanRepository penjualanRepository;
    @Autowired private PegawaiRepository pegawaiRepository;
    @Autowired private KategoriRepository kategoriRepository;
    @Autowired private ProdukRepository produkRepository;

    private TransactionTemplate tx;
    private Fixture fixture;

    @BeforeEach
    void createCommittedFixture() {
        assertTrue(environment.getProperty("spring.datasource.url", "")
                .contains("/sistem_informasi_warkop_test"), "test must use the isolated test database");
        assertEquals("sistem_informasi_warkop_test",
                jdbc.queryForObject("SELECT DATABASE()", String.class));
        assertEquals("none", environment.getProperty("spring.jpa.hibernate.ddl-auto"));
        tx = new TransactionTemplate(transactionManager);
        fixture = tx.execute(status -> {
            String unique = UUID.randomUUID().toString().replace("-", "");
            Kategori category = new Kategori();
            category.setNamaKategori("pay-lifecycle-cat-" + unique);
            category = kategoriRepository.saveAndFlush(category);
            Pegawai employee = new Pegawai();
            employee.setNamaPegawai("Payment Lifecycle Fixture");
            employee.setUsername("pay_lifecycle_" + unique);
            employee.setPasswordHash("test-fixture-hash-not-used");
            employee.setPeran("kasir");
            employee.setAktif(true);
            employee = pegawaiRepository.saveAndFlush(employee);
            Produk first = product(category, "pay-life-a-" + unique, 20);
            Produk second = product(category, "pay-life-b-" + unique, 20);
            first = produkRepository.saveAndFlush(first);
            second = produkRepository.saveAndFlush(second);
            return new Fixture(employee.getIdPegawai(), category.getIdKategori(),
                    first.getIdProduk(), second.getIdProduk());
        });
        assertNotNull(fixture);
    }

    @AfterEach
    void cleanupOnlyFixtureData() {
        if (fixture == null || tx == null) return;
        tx.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM detail_penjualan WHERE id_penjualan IN "
                    + "(SELECT id_penjualan FROM penjualan WHERE id_pegawai = ?)", fixture.employeeId());
            jdbc.update("DELETE FROM pembayaran WHERE id_penjualan IN "
                    + "(SELECT id_penjualan FROM penjualan WHERE id_pegawai = ?)", fixture.employeeId());
            jdbc.update("DELETE FROM penjualan WHERE id_pegawai = ?", fixture.employeeId());
            jdbc.update("DELETE FROM produk WHERE id_produk IN (?, ?)", fixture.firstProductId(), fixture.secondProductId());
            jdbc.update("DELETE FROM kategori WHERE id_kategori = ?", fixture.categoryId());
            jdbc.update("DELETE FROM pegawai WHERE id_pegawai = ?", fixture.employeeId());
        });
    }

    @Test
    void directCheckoutSupportsCashAndManualQris() {
        PenjualanResponse cash = penjualanService.tambahPenjualan(
                request("Tunai", detail(fixture.firstProductId(), 1)), fixture.employeeId());
        PenjualanResponse qris = penjualanService.tambahPenjualan(
                request("QRIS", detail(fixture.firstProductId(), 1)), fixture.employeeId());
        assertEquals("selesai", cash.getStatus());
        assertEquals("Tunai", cash.getPembayaran().getMetode());
        assertEquals("selesai", qris.getStatus());
        assertEquals("QRIS", qris.getPembayaran().getMetode());
        assertEquals(18, stock(fixture.firstProductId()));
        assertEquals(2, count("SELECT COUNT(*) FROM pembayaran b JOIN penjualan p "
                + "ON p.id_penjualan=b.id_penjualan WHERE p.id_pegawai=?", fixture.employeeId()));
    }

    @Test
    void deferredOrdersHaveNoPaymentThenCashAndQrisConfirmationDoNotChangeStockAgain() {
        PenjualanResponse cashOrder = pending(fixture.firstProductId());
        PenjualanResponse qrisOrder = pending(fixture.secondProductId());
        assertEquals("menunggu_pembayaran", cashOrder.getStatus());
        assertNull(cashOrder.getPembayaran());
        assertEquals(0, count("SELECT COUNT(*) FROM pembayaran WHERE id_penjualan IN (?, ?)",
                cashOrder.getIdPenjualan(), qrisOrder.getIdPenjualan()));
        int stockAfterOrder = stock(fixture.firstProductId());

        PenjualanResponse cashPaid = penjualanService.konfirmasiPembayaran(
                cashOrder.getIdPenjualan(), "Tunai", fixture.employeeId());
        PenjualanResponse qrisPaid = penjualanService.konfirmasiPembayaran(
                qrisOrder.getIdPenjualan(), "QRIS", fixture.employeeId());
        assertEquals("selesai", cashPaid.getStatus());
        assertEquals("Tunai", cashPaid.getPembayaran().getMetode());
        assertEquals("QRIS", qrisPaid.getPembayaran().getMetode());
        assertEquals(stockAfterOrder, stock(fixture.firstProductId()),
                "payment confirmation must not decrement stock again");
        assertEquals(2, count("SELECT COUNT(*) FROM pembayaran WHERE id_penjualan IN (?, ?)",
                cashOrder.getIdPenjualan(), qrisOrder.getIdPenjualan()));
        assertEquals(0, penjualanService.getPesananMenungguPembayaran().stream()
                .filter(sale -> sale.getIdPenjualan().equals(cashOrder.getIdPenjualan())
                        || sale.getIdPenjualan().equals(qrisOrder.getIdPenjualan())).count());
        assertTrue(penjualanService.getAllPenjualan().stream()
                .filter(sale -> sale.getIdPenjualan().equals(cashOrder.getIdPenjualan())
                        || sale.getIdPenjualan().equals(qrisOrder.getIdPenjualan()))
                .allMatch(sale -> "selesai".equals(sale.getStatus()) && sale.getPembayaran() != null));
    }

    @Test
    void cancellationRestoresStockOnceAndCompletedOrCancelledOrdersCannotBeProcessedAgain() {
        PenjualanResponse pending = pending(fixture.firstProductId());
        assertEquals(19, stock(fixture.firstProductId()));
        PenjualanResponse cancelled = penjualanService
                .batalkanPesananMenungguPembayaran(pending.getIdPenjualan(), fixture.employeeId());
        assertEquals("dibatalkan", cancelled.getStatus());
        assertEquals(20, stock(fixture.firstProductId()));
        assertThrows(StatusTransaksiTidakValidException.class,
                () -> penjualanService.batalkanPesananMenungguPembayaran(
                        pending.getIdPenjualan(), fixture.employeeId()));
        assertThrows(StatusTransaksiTidakValidException.class,
                () -> penjualanService.konfirmasiPembayaran(
                        pending.getIdPenjualan(), "Tunai", fixture.employeeId()));
        assertEquals(20, stock(fixture.firstProductId()));
        PenjualanResponse historySale = penjualanService.getAllPenjualan().stream()
                .filter(sale -> sale.getIdPenjualan().equals(pending.getIdPenjualan()))
                .findFirst().orElseThrow();
        assertEquals("dibatalkan", historySale.getStatus());
        assertNull(historySale.getPembayaran());

        PenjualanResponse paid = penjualanService.tambahPenjualan(
                request("Tunai", detail(fixture.firstProductId(), 1)), fixture.employeeId());
        assertThrows(StatusTransaksiTidakValidException.class,
                () -> penjualanService.batalkanPesananMenungguPembayaran(
                        paid.getIdPenjualan(), fixture.employeeId()));
        assertThrows(StatusTransaksiTidakValidException.class,
                () -> penjualanService.konfirmasiPembayaran(
                        paid.getIdPenjualan(), "QRIS", fixture.employeeId()));
    }

    @Test
    void concurrentPaymentConfirmationCreatesExactlyOnePayment() throws Exception {
        PenjualanResponse pending = pending(fixture.firstProductId());
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> first = workers.submit(() -> confirmWorker(pending, "Tunai", ready, start));
            Future<Boolean> second = workers.submit(() -> confirmWorker(pending, "QRIS", ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            assertNotEquals(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            workers.shutdown();
            assertTrue(workers.awaitTermination(20, TimeUnit.SECONDS));
        }
        assertEquals(1, count("SELECT COUNT(*) FROM pembayaran WHERE id_penjualan = ?",
                pending.getIdPenjualan()));
        assertEquals("selesai", penjualanRepository.findById(pending.getIdPenjualan()).orElseThrow().getStatus());
        assertEquals(19, stock(fixture.firstProductId()));
    }

    @Test
    void dashboardRevenueIgnoresPendingAndCancelledOrders() {
        BigDecimal baseline = dashboardService.getSummary().getTotalPendapatan();
        PenjualanResponse pending = pending(fixture.firstProductId());
        penjualanService.batalkanPesananMenungguPembayaran(
                pending.getIdPenjualan(), fixture.employeeId());
        assertEquals(0, baseline.compareTo(dashboardService.getSummary().getTotalPendapatan()));

        penjualanService.tambahPenjualan(request("QRIS", detail(fixture.firstProductId(), 1)),
                fixture.employeeId());
        assertEquals(0, baseline.add(new BigDecimal("12000.00"))
                .compareTo(dashboardService.getSummary().getTotalPendapatan()));
    }

    @Test
    void cancellationFailureRollsBackEarlierStockRestoration() {
        PenjualanResponse pending = penjualanService.buatPesananMenungguPembayaran(
                request(null, detail(fixture.firstProductId(), 1), detail(fixture.secondProductId(), 1)),
                fixture.employeeId());
        tx.executeWithoutResult(status -> {
            Produk last = produkRepository.findById(fixture.secondProductId()).orElseThrow();
            last.setStok(Integer.MAX_VALUE);
            produkRepository.saveAndFlush(last);
        });
        int firstStockBeforeCancellation = stock(fixture.firstProductId());
        assertThrows(ArithmeticException.class, () -> penjualanService
                .batalkanPesananMenungguPembayaran(pending.getIdPenjualan(), fixture.employeeId()));
        assertEquals(firstStockBeforeCancellation, stock(fixture.firstProductId()));
        assertEquals("menunggu_pembayaran",
                penjualanRepository.findById(pending.getIdPenjualan()).orElseThrow().getStatus());
    }

    private boolean confirmWorker(PenjualanResponse sale, String method,
            CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        assertTrue(start.await(10, TimeUnit.SECONDS));
        try {
            penjualanService.konfirmasiPembayaran(sale.getIdPenjualan(), method, fixture.employeeId());
            return true;
        } catch (StatusTransaksiTidakValidException rejected) {
            return false;
        }
    }

    private PenjualanResponse pending(Integer productId) {
        return penjualanService.buatPesananMenungguPembayaran(
                request(null, detail(productId, 1)), fixture.employeeId());
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private int stock(Integer productId) {
        return produkRepository.findById(productId).orElseThrow().getStok();
    }

    private static PenjualanRequest request(String method, DetailPenjualanRequest... details) {
        PenjualanRequest request = new PenjualanRequest();
        request.setMetode(method);
        request.setDetail(List.of(details));
        return request;
    }

    private static DetailPenjualanRequest detail(Integer productId, int quantity) {
        DetailPenjualanRequest detail = new DetailPenjualanRequest();
        detail.setIdProduk(productId);
        detail.setKuantitas(quantity);
        return detail;
    }

    private static Produk product(Kategori category, String name, int stock) {
        Produk product = new Produk();
        product.setKategori(category);
        product.setNamaProduk(name);
        product.setHarga(new BigDecimal("12000.00"));
        product.setStok(stock);
        product.setAktif(true);
        return product;
    }

    private record Fixture(Integer employeeId, Integer categoryId,
            Integer firstProductId, Integer secondProductId) {}
}
