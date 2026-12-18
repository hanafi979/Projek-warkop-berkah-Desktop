package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import org.junit.jupiter.api.Test;

class LaporanPendapatanPanelTest {
    @Test
    void adminHasReportSectionAndCashierIsDeniedNavigationAndPanelAccess() throws Exception {
        assertTrue(RoleAccess.visibleSections(session("admin")).contains(RoleAccess.REVENUE_REPORT));
        assertTrue(RoleAccess.canAccessSection(session("admin"), RoleAccess.REVENUE_REPORT));
        assertFalse(RoleAccess.visibleSections(session("kasir")).contains(RoleAccess.REVENUE_REPORT));
        assertFalse(RoleAccess.canAccessSection(session("kasir"), RoleAccess.REVENUE_REPORT));
        ApiClient cashierClient = client("http://127.0.0.1:1", "kasir");
        AtomicReference<Throwable> denial = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try { new LaporanPendapatanPanel(cashierClient); }
            catch (Throwable error) { denial.set(error); }
        });
        assertTrue(denial.get() instanceof SecurityException);
    }

    @Test
    void transactionDetailsFilterByPaymentDateForDailyAndMonthlyAndExcludeUnpaidOrCanceled() {
        List<Map<String, Object>> transactions = List.of(
                sale(1, "selesai", "2026-12-09T08:00:00", payment("2026-12-10T12:00:00", "Tunai", "12000")),
                sale(2, "selesai", "2026-12-10T08:00:00", payment("2026-12-10T18:00:00", "QRIS", "15000")),
                sale(3, "selesai", "2026-12-08T08:00:00", payment("2026-12-11T09:00:00", "Tunai", "9000")),
                sale(4, "menunggu_pembayaran", "2026-12-10T10:00:00", null),
                sale(5, "dibatalkan", "2026-12-10T11:00:00", null),
                sale(6, "selesai", "2026-11-30T23:00:00", payment("2026-12-01T00:00:00", "Tunai", "7000")));

        List<LaporanPendapatanPanel.PaymentDetail> daily = LaporanPendapatanPanel.transactionsForPeriod(
                transactions, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 11));
        List<LaporanPendapatanPanel.PaymentDetail> monthly = LaporanPendapatanPanel.transactionsForPeriod(
                transactions, LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1));

        assertEquals(List.of(2L, 1L), daily.stream().map(row -> ((Number) row.idPenjualan()).longValue()).toList());
        assertEquals(List.of("QRIS", "Tunai"), daily.stream().map(LaporanPendapatanPanel.PaymentDetail::metode)
                .toList());
        assertEquals(List.of("-", "-"), daily.stream().map(LaporanPendapatanPanel.PaymentDetail::namaPesanan).toList());
        assertEquals(new BigDecimal("15000"), daily.get(0).jumlahBayar());
        assertEquals(List.of(3L, 2L, 1L, 6L), monthly.stream()
                .map(row -> ((Number) row.idPenjualan()).longValue()).toList());
    }

    @Test
    void soldProductDetailsUsePaymentPeriodAndExcludePendingOrCanceledOrders() {
        Map<String, Object> paid = sale(11, "selesai", "2026-12-09T23:55:00",
                payment("2026-12-10T00:05:00", "Tunai", "42000"));
        paid.put("detail", List.of(
                Map.of("idProduk", 4, "namaProduk", "Kopi Susu", "kuantitas", 2,
                        "hargaSatuan", new BigDecimal("15000"), "subtotal", new BigDecimal("30000")),
                Map.of("idProduk", 8, "namaProduk", "Roti Bakar", "kuantitas", 1,
                        "hargaSatuan", new BigDecimal("12000"), "subtotal", new BigDecimal("12000"))));
        Map<String, Object> pending = sale(12, "menunggu_pembayaran", "2026-12-10T08:00:00", null);
        pending.put("detail", List.of(Map.of("namaProduk", "Jangan tampil", "kuantitas", 1,
                "hargaSatuan", new BigDecimal("1"), "subtotal", new BigDecimal("1"))));
        Map<String, Object> canceled = sale(13, "dibatalkan", "2026-12-10T09:00:00", null);
        canceled.put("detail", List.of(Map.of("namaProduk", "Jangan tampil", "kuantitas", 1,
                "hargaSatuan", new BigDecimal("1"), "subtotal", new BigDecimal("1"))));

        List<LaporanPendapatanPanel.ProductDetail> products = LaporanPendapatanPanel.productsForPeriod(
                List.of(paid, pending, canceled), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 11));

        assertEquals(2, products.size());
        assertEquals(List.of("Kopi Susu", "Roti Bakar"),
                products.stream().map(LaporanPendapatanPanel.ProductDetail::namaProduk).toList());
        assertEquals(List.of(2, 1), products.stream().map(row -> ((Number) row.jumlah()).intValue()).toList());
        assertEquals(List.of(11L, 11L), products.stream()
                .map(row -> ((Number) row.idPenjualan()).longValue()).toList());
        assertEquals(new BigDecimal("30000"), products.get(0).subtotal());
    }

    @Test
    void transactionDetailsShowEmptyErrorAndRefreshFromApi() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = server();
        server.createContext("/api/laporan/pendapatan/harian", exchange -> respond(exchange, 200,
                dailyJson(0, "0.00")));
        server.createContext("/api/penjualan", exchange -> {
            if (calls.incrementAndGet() == 1) respond(exchange, 200, "[]");
            else respond(exchange, 500, "{\"message\":\"riwayat sementara gagal\"}");
        });
        server.start();
        try {
            LaporanPendapatanPanel panel = createPanel(server);
            awaitText(panel, "detailFeedback", "Tidak ada transaksi lunas pada periode ini.");
            JTable table = field(panel, "detailTable", JTable.class);
            assertEquals(0, rowCount(table));
            SwingUtilities.invokeAndWait(() -> fieldUnchecked(panel, "loadButton", javax.swing.JButton.class).doClick());
            awaitFeedbackContains(panel, "Tidak ada transaksi pada tanggal ini.");
            awaitTextContains(panel, "detailFeedback", "Rincian transaksi gagal dimuat (HTTP 500): riwayat sementara gagal");
            assertEquals(2, calls.get());
        } finally { server.stop(0); }
    }

    @Test
    void displaysDailyAndMonthlyPaymentDetailsInDescendingPaymentTime() throws Exception {
        HttpServer server = server();
        server.createContext("/api/laporan/pendapatan/harian", exchange -> respond(exchange, 200,
                dailyJson(2, "27000.00")));
        server.createContext("/api/laporan/pendapatan/bulanan", exchange -> respond(exchange, 200, monthlyJson()));
        server.createContext("/api/penjualan", exchange -> respond(exchange, 200, """
                [
                  {"idPenjualan":1,"tanggalPenjualan":"2026-12-09T08:00:00","namaPegawai":"Ayu","status":"selesai","detail":[{"namaProduk":"Kopi Hitam"}],"pembayaran":{"tanggalPembayaran":"2026-12-10T12:00:00","metode":"Tunai","jumlahBayar":12000}},
                  {"idPenjualan":2,"tanggalPenjualan":"2026-12-10T08:00:00","namaPegawai":"Budi","status":"selesai","detail":[{"namaProduk":"Kopi Susu"},{"namaProduk":"Kopi Susu"},{"namaProduk":"Roti Bakar"}],"pembayaran":{"tanggalPembayaran":"2026-12-10T18:00:00","metode":"QRIS","jumlahBayar":15000}},
                  {"idPenjualan":3,"tanggalPenjualan":"2026-12-08T08:00:00","namaPegawai":"Cici","status":"selesai","pembayaran":{"tanggalPembayaran":"2026-12-11T09:00:00","metode":"Tunai","jumlahBayar":9000}},
                  {"idPenjualan":4,"tanggalPenjualan":"2026-12-10T10:00:00","namaPegawai":"Dedi","status":"menunggu_pembayaran","pembayaran":null},
                  {"idPenjualan":5,"tanggalPenjualan":"2026-12-10T11:00:00","namaPegawai":"Eka","status":"dibatalkan","pembayaran":null}
                ]
                """));
        server.start();
        try {
            LaporanPendapatanPanel panel = createPanel(server);
            JTable table = field(panel, "detailTable", JTable.class);
            SwingUtilities.invokeAndWait(() -> {
                JSpinner date = fieldUnchecked(panel, "dateSpinner", JSpinner.class);
                date.setValue(Date.from(LocalDate.of(2026, 12, 10).atStartOfDay(ZoneId.systemDefault()).toInstant()));
                fieldUnchecked(panel, "loadButton", javax.swing.JButton.class).doClick();
            });
            awaitRows(table, 2);
            assertEquals("2", cell(table, 0, 0));
            assertEquals("Budi", cell(table, 0, 2));
            assertEquals("Kopi Susu, Roti Bakar", cell(table, 0, 3));
            assertEquals("QRIS", cell(table, 0, 4));
            assertTrue(cell(table, 0, 5).contains("15.000"));
            assertEquals("1", cell(table, 1, 0));

            SwingUtilities.invokeAndWait(() -> {
                fieldUnchecked(panel, "monthCombo", JComboBox.class).setSelectedIndex(11);
                fieldUnchecked(panel, "yearSpinner", JSpinner.class).setValue(2026);
                fieldUnchecked(panel, "modeCombo", JComboBox.class).setSelectedItem("Bulanan");
                fieldUnchecked(panel, "loadButton", javax.swing.JButton.class).doClick();
            });
            awaitRows(table, 3);
            assertEquals("3", cell(table, 0, 0));
            assertEquals("2", cell(table, 1, 0));
            assertEquals("1", cell(table, 2, 0));
        } finally { server.stop(0); }
    }

    @Test
    void loadsDailySummaryAndMonthlyRecapWithModeSpecificControls() throws Exception {
        HttpServer server = server();
        server.createContext("/api/laporan/pendapatan/harian", exchange -> respond(exchange, 200, dailyJson(25, "125000.00")));
        server.createContext("/api/laporan/pendapatan/bulanan", exchange -> {
            assertEquals("bulan=12&tahun=2026", exchange.getRequestURI().getRawQuery());
            respond(exchange, 200, monthlyJson());
        });
        server.start();
        try {
            LaporanPendapatanPanel panel = createPanel(server);
            awaitFeedback(panel, "Laporan berhasil dimuat dari API.");
            assertTrue(text(panel, "revenueValue").contains("125.000"));
            assertEquals("25", text(panel, "countValue"));
            assertTrue(text(panel, "cashValue").contains("75.000"));
            assertTrue(text(panel, "qrisValue").contains("50.000"));
            assertTrue(text(panel, "averageValue").contains("5.000"));
            JTable table = field(panel, "dailyTable", JTable.class);
            assertEquals(0, rowCount(table));

            SwingUtilities.invokeAndWait(() -> {
                fieldUnchecked(panel, "monthCombo", JComboBox.class).setSelectedIndex(11);
                fieldUnchecked(panel, "yearSpinner", JSpinner.class).setValue(2026);
                fieldUnchecked(panel, "modeCombo", JComboBox.class).setSelectedItem("Bulanan");
                fieldUnchecked(panel, "loadButton", javax.swing.JButton.class).doClick();
            });
            awaitRows(table, 2);
            assertTrue(cell(table, 0, 0).startsWith("02 Des"));
            assertEquals(0L, ((Number) cellValue(table, 1, 1)).longValue());
            assertTrue(cell(table, 1, 2).contains("0"));
            assertTrue(((javax.swing.JPanel) monthlyCardComponent(panel)).isVisible());
        } finally { server.stop(0); }
    }

    @Test
    void emptyAndForbiddenResponsesHaveClearFeedbackAndLoadingState() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch requestStarted = new CountDownLatch(1);
        HttpServer server = server();
        server.createContext("/api/laporan/pendapatan/harian", exchange -> {
            requestStarted.countDown();
            try { release.await(2, TimeUnit.SECONDS); }
            catch (InterruptedException error) { Thread.currentThread().interrupt(); }
            respond(exchange, 200, dailyJson(0, "0.00"));
        });
        server.createContext("/api/laporan/pendapatan/bulanan", exchange -> respond(exchange, 403,
                "{\"message\":\"khusus admin\"}"));
        server.start();
        try {
            LaporanPendapatanPanel panel = createPanel(server);
            assertTrue(requestStarted.await(2, TimeUnit.SECONDS));
            assertTrue(text(panel, "feedback").contains("Memuat laporan"));
            release.countDown();
            awaitFeedback(panel, "Tidak ada transaksi pada tanggal ini.");
            assertTrue(text(panel, "revenueValue").contains("0"));
            SwingUtilities.invokeAndWait(() -> {
                fieldUnchecked(panel, "modeCombo", JComboBox.class).setSelectedItem("Bulanan");
                fieldUnchecked(panel, "loadButton", javax.swing.JButton.class).doClick();
            });
            awaitFeedbackContains(panel, "Akses ditolak (HTTP 403)");
        } finally { release.countDown(); server.stop(0); }
    }

    @Test
    void changingPeriodDiscardsLateResponseFromPreviousRequest() throws Exception {
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = server();
        server.createContext("/api/laporan/pendapatan/harian", exchange -> {
            if (calls.incrementAndGet() == 1) {
                firstStarted.countDown();
                try { releaseFirst.await(3, TimeUnit.SECONDS); }
                catch (InterruptedException error) { Thread.currentThread().interrupt(); }
                respond(exchange, 200, dailyJson(10, "10000.00"));
            } else respond(exchange, 200, dailyJson(22, "22000.00"));
        });
        server.start();
        try {
            LaporanPendapatanPanel panel = createPanel(server);
            assertTrue(firstStarted.await(2, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> {
                JSpinner date = fieldUnchecked(panel, "dateSpinner", JSpinner.class);
                LocalDate next = LocalDate.now().plusDays(1);
                date.setValue(Date.from(next.atStartOfDay(ZoneId.systemDefault()).toInstant()));
                fieldUnchecked(panel, "loadButton", javax.swing.JButton.class).doClick();
            });
            awaitText(panel, "countValue", "22");
            releaseFirst.countDown();
            Thread.sleep(150);
            assertEquals("22", text(panel, "countValue"));
        } finally { releaseFirst.countDown(); server.stop(0); }
    }

    private static LaporanPendapatanPanel createPanel(HttpServer server) throws Exception {
        AtomicReference<LaporanPendapatanPanel> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> result.set(new LaporanPendapatanPanel(client(
                "http://127.0.0.1:" + server.getAddress().getPort(), "admin"))));
        return result.get();
    }

    private static ApiClient client(String url, String role) {
        AuthSessionManager session = session(role);
        return new ApiClient(url, session);
    }

    private static AuthSessionManager session(String role) {
        AuthSessionManager session = new AuthSessionManager(new MemoryStore());
        session.acceptLogin(new ApiClient.LoginTokens("access", "refresh", 1, "Pengguna", role));
        return session;
    }

    private static String dailyJson(long count, String revenue) {
        String cash = count == 0 ? "0.00" : "75000.00";
        String qris = count == 0 ? "0.00" : "50000.00";
        return "{\"periode\":\"harian\",\"tanggal\":\"" + LocalDate.now() + "\",\"bulan\":null,\"tahun\":null,"
                + "\"jumlahTransaksi\":" + count + ",\"totalPendapatan\":" + revenue
                + ",\"totalTunai\":" + cash + ",\"totalQris\":" + qris
                + ",\"rataRataTransaksi\":5000.00,\"rekapHarian\":null}";
    }

    private static String monthlyJson() {
        return "{\"periode\":\"bulanan\",\"tanggal\":null,\"bulan\":12,\"tahun\":2026,"
                + "\"jumlahTransaksi\":1,\"totalPendapatan\":50000.00,\"totalTunai\":50000.00,"
                + "\"totalQris\":0,\"rataRataTransaksi\":50000.00,\"rekapHarian\":["
                + "{\"tanggal\":\"2026-12-02\",\"jumlahTransaksi\":1,\"totalPendapatan\":50000.00},"
                + "{\"tanggal\":\"2026-12-03\",\"jumlahTransaksi\":0,\"totalPendapatan\":0}] }";
    }

    private static String text(LaporanPendapatanPanel panel, String name) throws Exception {
        AtomicReference<String> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> result.set(fieldUnchecked(panel, name, JLabel.class).getText()));
        return result.get();
    }

    private static void awaitFeedback(LaporanPendapatanPanel panel, String value) throws Exception {
        awaitText(panel, "feedback", value);
    }

    private static void awaitFeedbackContains(LaporanPendapatanPanel panel, String value) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < until) {
            if (text(panel, "feedback").contains(value)) return;
            Thread.sleep(15);
        }
        throw new AssertionError("Feedback tidak memuat: " + value + "; aktual=" + text(panel, "feedback"));
    }

    private static void awaitTextContains(LaporanPendapatanPanel panel, String fieldName, String value)
            throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < until) {
            if (text(panel, fieldName).contains(value)) return;
            Thread.sleep(15);
        }
        throw new AssertionError("Teks tidak memuat: " + value + "; aktual=" + text(panel, fieldName));
    }

    private static void awaitText(LaporanPendapatanPanel panel, String fieldName, String value) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < until) {
            if (value.equals(text(panel, fieldName))) return;
            Thread.sleep(15);
        }
        throw new AssertionError("Nilai tidak berubah ke " + value + ": " + text(panel, fieldName));
    }

    private static void awaitRows(JTable table, int count) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < until) {
            if (rowCount(table) == count) return;
            Thread.sleep(15);
        }
        throw new AssertionError("Jumlah rekap tidak sesuai");
    }

    private static int rowCount(JTable table) throws Exception {
        AtomicReference<Integer> rows = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> rows.set(table.getRowCount()));
        return rows.get();
    }

    private static Object cellValue(JTable table, int row, int column) throws Exception {
        AtomicReference<Object> value = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> value.set(table.getValueAt(row, column)));
        return value.get();
    }

    private static String cell(JTable table, int row, int column) throws Exception {
        return String.valueOf(cellValue(table, row, column));
    }

    private static Map<String, Object> sale(long id, String status, String soldAt, Map<String, Object> payment) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("idPenjualan", id);
        result.put("status", status);
        result.put("tanggalPenjualan", soldAt);
        result.put("pembayaran", payment);
        return result;
    }

    private static Map<String, Object> payment(String paidAt, String method, String amount) {
        return Map.of("tanggalPembayaran", paidAt, "metode", method,
                "jumlahBayar", new BigDecimal(amount));
    }

    private static Object monthlyCardComponent(LaporanPendapatanPanel panel) throws Exception {
        return field(panel, "monthlyCard", JPanel.class);
    }

    private static <T> T field(Object target, String name, Class<T> type) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(target));
    }

    private static <T> T fieldUnchecked(Object target, String name, Class<T> type) {
        try { return field(target, name, type); }
        catch (Exception error) { throw new IllegalStateException(error); }
    }

    private static HttpServer server() throws IOException {
        return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) { output.write(bytes); }
    }

    private static final class MemoryStore implements SessionCredentialStore {
        private StoredSession value;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(value); }
        @Override public void write(StoredSession session) { value = session; }
        @Override public void clear() { value = null; }
    }
}
