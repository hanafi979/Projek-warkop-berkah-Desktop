package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class DashboardPanelTest {
    private static final ZoneId JAKARTA = ZoneId.of("Asia/Jakarta");

    @Test
    void calculatesTodayAndSevenDayRevenueFromCompletedPaymentDatesOnly() {
        LocalDate today = LocalDate.now(JAKARTA);
        List<Map<String, Object>> transactions = List.of(
                sale(1, "selesai", today.minusDays(2), today, "12500.50"),
                sale(2, "selesai", today.minusDays(1), today.minusDays(3), "7000.00"),
                sale(3, "selesai", today.minusDays(1), today.minusDays(6), "2500.00"),
                sale(4, "selesai", today.minusDays(20), today.minusDays(7), "99000.00"),
                sale(5, "menunggu_pembayaran", today, today, "40000.00"),
                sale(6, "dibatalkan", today, today, "50000.00"),
                sale(7, "selesai", today.minusDays(1), today, "3000.00"));

        DashboardPanel.RevenueData data = DashboardPanel.calculateRevenueData(transactions, today);

        assertEquals(7, data.points().size());
        assertEquals(today.minusDays(6), data.points().get(0).date());
        assertEquals(today, data.points().get(6).date());
        assertEquals(new BigDecimal("15500.50"), data.todayRevenue());
        assertEquals(2L, data.todayTransactionCount());
        assertEquals(new BigDecimal("2500.00"), data.points().get(0).amount());
        assertEquals(new BigDecimal("0"), data.points().get(1).amount());
        assertEquals(new BigDecimal("7000.00"), data.points().get(3).amount());
        assertEquals(new BigDecimal("15500.50"), data.points().get(6).amount());
        assertFalse(data.points().stream().anyMatch(point -> point.date().equals(today.minusDays(7))));
        assertTrue(data.hasTransactions());
    }

    @Test
    void emptySevenDayPeriodContainsSevenZeroPoints() {
        LocalDate today = LocalDate.now(JAKARTA);
        DashboardPanel.RevenueData data = DashboardPanel.calculateRevenueData(List.of(), today);

        assertEquals(7, data.points().size());
        assertEquals(today.minusDays(6), data.points().get(0).date());
        assertEquals(today, data.points().get(6).date());
        assertTrue(data.points().stream().allMatch(point -> point.amount().compareTo(BigDecimal.ZERO) == 0));
        assertEquals(0L, data.todayTransactionCount());
        assertEquals(BigDecimal.ZERO, data.todayRevenue());
        assertFalse(data.hasTransactions());
    }

    @Test
    void dashboardShowsApiFailureForRevenueChart() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/dashboard/summary", exchange -> respond(exchange, 200,
                "{\"totalProduk\":1,\"totalKategori\":1,\"totalPegawaiAktif\":1,"
                + "\"totalTransaksi\":1,\"totalPendapatan\":1000,\"penjualanTerbaru\":[]}"));
        server.createContext("/api/penjualan", exchange -> respond(exchange, 500,
                "{\"message\":\"API sedang gagal\"}"));
        server.start();
        try {
            AtomicReference<DashboardPanel> panelRef = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> panelRef.set(new DashboardPanel(client(server))));
            DashboardPanel panel = panelRef.get();
            awaitText(panel, "chartFeedback", "Grafik gagal dimuat: HTTP 500: API sedang gagal");
            assertEquals("1", text(panel, "salesValue"));
            assertTrue(text(panel, "feedback").contains("data grafik gagal"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void recentTransactionsShowAllDistinctProductNamesFromAlreadyLoadedSales() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/dashboard/summary", exchange -> respond(exchange, 200,
                "{\"totalProduk\":1,\"totalKategori\":1,\"totalPegawaiAktif\":1,"
                + "\"totalTransaksi\":1,\"totalPendapatan\":12000,\"penjualanTerbaru\":[]}"));
        server.createContext("/api/penjualan", exchange -> respond(exchange, 200, """
                [{"idPenjualan":52,"tanggalPenjualan":"2026-12-12T10:00:00","namaPegawai":"Ayu",
                  "total":12000,"status":"selesai","pembayaran":{"tanggalPembayaran":"2026-12-12T10:01:00"},
                  "detail":[{"namaProduk":"Kopi Hitam"},{"namaProduk":"Kopi Hitam"},{"namaProduk":"Roti Bakar"}]}]
                """));
        server.start();
        try {
            AtomicReference<DashboardPanel> panelRef = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> panelRef.set(new DashboardPanel(client(server))));
            JTable table = field(panelRef.get(), "recentTable", JTable.class);
            awaitRows(table, 1);
            assertEquals("Kopi Hitam, Roti Bakar", table.getValueAt(0, 3));
        } finally {
            server.stop(0);
        }
    }

    private static Map<String, Object> sale(long id, String status, LocalDate saleDate,
            LocalDate paidDate, String amount) {
        return Map.of("idPenjualan", id, "status", status,
                "tanggalPenjualan", saleDate.atTime(9, 0).toString(),
                "pembayaran", Map.of("tanggalPembayaran", paidDate.atTime(10, 0).toString(),
                        "jumlahBayar", new BigDecimal(amount)));
    }

    private static ApiClient client(HttpServer server) {
        AuthSessionManager session = new AuthSessionManager(new MemoryStore());
        session.acceptLogin(new ApiClient.LoginTokens("access", "refresh", 1, "Admin", "admin"));
        return new ApiClient("http://127.0.0.1:" + server.getAddress().getPort(), session);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) { output.write(bytes); }
    }

    private static String text(DashboardPanel panel, String fieldName) throws Exception {
        AtomicReference<String> value = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> value.set(field(panel, fieldName, JLabel.class).getText()));
        return value.get();
    }

    private static JTable field(DashboardPanel panel, String fieldName, Class<JTable> type) {
        try {
            java.lang.reflect.Field field = panel.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return type.cast(field.get(panel));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void awaitRows(JTable table, int expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            if (table.getRowCount() == expected) return;
            Thread.sleep(15);
        }
        throw new AssertionError("Dashboard recent rows did not load");
    }

    private static void awaitText(DashboardPanel panel, String fieldName, String expected) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < end) {
            if (expected.equals(text(panel, fieldName))) return;
            Thread.sleep(15);
        }
        throw new AssertionError("Nilai tidak berubah menjadi: " + expected + "; aktual=" + text(panel, fieldName));
    }

    private static <T> T field(Object target, String name, Class<T> type) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return type.cast(field.get(target));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static final class MemoryStore implements SessionCredentialStore {
        private StoredSession value;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(value); }
        @Override public void write(StoredSession session) { value = session; }
        @Override public void clear() { value = null; }
    }
}
