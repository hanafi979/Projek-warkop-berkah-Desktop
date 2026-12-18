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
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JLabel;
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
        server.createContext("/api/produk", exchange -> respond(exchange, 200, "[]"));
        server.start();
        try {
            AtomicReference<DashboardPanel> panelRef = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> panelRef.set(new DashboardPanel(client(server))));
            DashboardPanel panel = panelRef.get();
            awaitText(panel, "chartFeedback", "Grafik gagal dimuat: HTTP 500: API sedang gagal");
            assertEquals("1", text(panel, "productsValue"));
            JLabel bestSellerEmpty = field(panel, "bestSellerEmptyState", JLabel.class);
            awaitText(panel, "chartFeedback", "Grafik gagal dimuat: HTTP 500: API sedang gagal");
            assertTrue(bestSellerEmpty.getText().contains("HTTP 500"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void bestSellerPanelUsesActualPaidSaleDetailsAndExcludesPendingSales() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/dashboard/summary", exchange -> respond(exchange, 200,
                "{\"totalProduk\":1,\"totalKategori\":1,\"totalPegawaiAktif\":1,"
                + "\"totalTransaksi\":1,\"totalPendapatan\":12000,\"penjualanTerbaru\":[]}"));
        server.createContext("/api/penjualan", exchange -> respond(exchange, 200, """
                [
                  {"idPenjualan":52,"status":"selesai","pembayaran":{"tanggalPembayaran":"2026-12-12T10:01:00"},
                   "detail":[{"namaProduk":"Kopi Hitam","kuantitas":3,"subtotal":15000},
                             {"namaProduk":"Roti Bakar","kuantitas":1,"subtotal":7000}]},
                  {"idPenjualan":53,"status":"selesai","pembayaran":{"tanggalPembayaran":"2026-12-12T11:01:00"},
                   "detail":[{"namaProduk":"Kopi Hitam","kuantitas":2,"subtotal":12000}]},
                  {"idPenjualan":54,"status":"menunggu_pembayaran",
                   "detail":[{"namaProduk":"Pending palsu","kuantitas":99,"subtotal":999999}]},
                  {"idPenjualan":55,"status":"dibatalkan",
                   "detail":[{"namaProduk":"Batal","kuantitas":88,"subtotal":888888}]}
                ]
                """));
        server.createContext("/api/produk", exchange -> respond(exchange, 200, "[]"));
        server.start();
        try {
            AtomicReference<DashboardPanel> panelRef = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> panelRef.set(new DashboardPanel(client(server))));
            DashboardPanel panel = panelRef.get();
            awaitText(panel, "productsValue", "1");
            javax.swing.JPanel bestSellers = field(panel, "bestSellerRows", javax.swing.JPanel.class);
            awaitComponentCount(bestSellers, 2);
            AtomicReference<List<String>> names = new AtomicReference<>();
            AtomicReference<List<String>> quantities = new AtomicReference<>();
            AtomicReference<List<String>> revenue = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                names.set(labelsNamed(bestSellers, "best-seller-product-name"));
                quantities.set(labelsNamed(bestSellers, "best-seller-quantity"));
                revenue.set(labelsNamed(bestSellers, "best-seller-revenue"));
            });
            assertEquals(List.of("Kopi Hitam", "Roti Bakar"), names.get());
            assertEquals(List.of("5 terjual", "1 terjual"), quantities.get());
            assertTrue(revenue.get().get(0).contains("27.000"));
            assertTrue(revenue.get().get(1).contains("7.000"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void dashboardShowsOnlyThreeStatsAndLoadsSortedLowStockProductsFromApi() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/dashboard/summary", exchange -> respond(exchange, 200,
                "{\"totalProduk\":4,\"totalKategori\":2,\"totalPegawaiAktif\":3,"
                + "\"totalTransaksi\":9,\"totalPendapatan\":50000}"));
        server.createContext("/api/penjualan", exchange -> respond(exchange, 200, "[]"));
        server.createContext("/api/produk", exchange -> respond(exchange, 200, """
                [
                  {"idProduk":1,"namaProduk":"Teh","stok":4,"aktif":true},
                  {"idProduk":2,"namaProduk":"Kopi","stok":1,"aktif":true},
                  {"idProduk":3,"namaProduk":"Susu","stok":0,"aktif":true},
                  {"idProduk":4,"namaProduk":"Nonaktif","stok":1,"aktif":false},
                  {"idProduk":5,"namaProduk":"Gula","stok":8,"aktif":true}
                ]
                """));
        server.start();
        try {
            AtomicReference<DashboardPanel> panelRef = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> panelRef.set(new DashboardPanel(client(server))));
            DashboardPanel panel = panelRef.get();
            awaitText(panel, "productsValue", "4");
            awaitText(panel, "chartFeedback", "Belum ada transaksi lunas dalam 7 hari terakhir.");
            awaitText(panel, "bestSellerEmptyState", "Belum ada rincian produk dari transaksi selesai.");
            javax.swing.JPanel summaryCards = field(panel, "summaryCards", javax.swing.JPanel.class);
            javax.swing.JPanel lowStockRows = field(panel, "lowStockRows", javax.swing.JPanel.class);
            AtomicReference<List<String>> statTitles = new AtomicReference<>();
            AtomicReference<List<String>> stockNames = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                statTitles.set(labelsNamed(summaryCards, "dashboard-stat-title"));
                stockNames.set(labelsNamed(lowStockRows, "low-stock-product-name"));
            });
            assertEquals(List.of("Total Produk", "Pendapatan Hari Ini", "Transaksi Hari Ini"), statTitles.get());
            assertEquals(List.of("Susu", "Kopi", "Teh"), stockNames.get());
            assertEquals(3, DashboardPanel.findLowStockProducts(List.of(
                    Map.of("namaProduk", "Teh", "stok", 4, "aktif", true),
                    Map.of("namaProduk", "Kopi", "stok", 1, "aktif", true),
                    Map.of("namaProduk", "Susu", "stok", 0, "aktif", true),
                    Map.of("namaProduk", "Nonaktif", "stok", 1, "aktif", false),
                    Map.of("namaProduk", "Gula", "stok", 8, "aktif", true))).size());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void lowStockThresholdIncludesOnlyActiveProductsAtFiveUnitsOrLessInAscendingOrder() {
        List<DashboardPanel.LowStockProduct> products = DashboardPanel.findLowStockProducts(List.of(
                Map.of("namaProduk", "Stok aman", "stok", 6, "aktif", true),
                Map.of("namaProduk", "B", "stok", 5, "aktif", true),
                Map.of("namaProduk", "A", "stok", 5, "aktif", true),
                Map.of("namaProduk", "Habis", "stok", 0, "aktif", true),
                Map.of("namaProduk", "Nonaktif", "stok", 1, "aktif", false)));
        assertEquals(List.of("Habis", "A", "B"), products.stream().map(DashboardPanel.LowStockProduct::name).toList());
        assertEquals(5, DashboardPanel.LOW_STOCK_THRESHOLD);
    }

    @Test
    void dashboardMiddleKeepsHalfWidthPanelsAndStacksWhenNarrow() {
        javax.swing.JPanel middle = new javax.swing.JPanel(new DashboardPanel.DashboardMiddleLayout(16, 300, 230));
        middle.add(new javax.swing.JPanel());
        middle.add(new javax.swing.JPanel());
        middle.setSize(1000, 250);
        middle.doLayout();
        assertEquals(middle.getComponent(0).getWidth(), middle.getComponent(1).getWidth());
        assertEquals(0, middle.getComponent(0).getX());
        assertTrue(middle.getComponent(1).getX() > middle.getComponent(0).getX());

        middle.setSize(580, 476);
        middle.doLayout();
        assertEquals(middle.getComponent(0).getX(), middle.getComponent(1).getX());
        assertTrue(middle.getComponent(1).getY() > middle.getComponent(0).getY());
    }

    @Test
    void threeSummaryCardsStretchAcrossTheEntireDashboardRow() {
        javax.swing.JPanel cards = new javax.swing.JPanel(new DashboardPanel.ResponsiveCardLayout(12, 12, 230, 126));
        cards.add(new javax.swing.JPanel());
        cards.add(new javax.swing.JPanel());
        cards.add(new javax.swing.JPanel());
        cards.setSize(1000, 126);
        cards.doLayout();
        int firstWidth = cards.getComponent(0).getWidth();
        assertTrue(Math.abs(firstWidth - cards.getComponent(1).getWidth()) <= 1);
        assertTrue(Math.abs(firstWidth - cards.getComponent(2).getWidth()) <= 1);
        assertEquals(1000, cards.getComponent(2).getX() + cards.getComponent(2).getWidth());
    }

    @Test
    void bestSellerAggregationUsesSettledLineQuantitiesAndSubtotals() {
        List<Map<String, Object>> sales = List.of(
                Map.of("idPenjualan", 1, "status", "selesai", "pembayaran", Map.of(), "detail", List.of(
                        Map.of("namaProduk", "Kopi", "kuantitas", 3, "subtotal", "15000"),
                        Map.of("namaProduk", "Roti", "kuantitas", 1, "subtotal", "7000"))),
                Map.of("idPenjualan", 2, "status", "selesai", "pembayaran", Map.of(), "detail", List.of(
                        Map.of("namaProduk", "Kopi", "kuantitas", 2, "subtotal", "12000"))),
                Map.of("idPenjualan", 3, "status", "menunggu_pembayaran", "detail", List.of(
                        Map.of("namaProduk", "Pending", "kuantitas", 99, "subtotal", "999999"))),
                Map.of("idPenjualan", 4, "status", "dibatalkan", "detail", List.of(
                        Map.of("namaProduk", "Batal", "kuantitas", 88, "subtotal", "888888"))));
        List<DashboardPanel.BestSellerProduct> result = DashboardPanel.calculateBestSellers(sales);
        assertEquals(List.of("Kopi", "Roti"), result.stream().map(DashboardPanel.BestSellerProduct::name).toList());
        assertEquals(List.of(5L, 1L), result.stream().map(DashboardPanel.BestSellerProduct::quantity).toList());
        assertEquals(List.of(new BigDecimal("27000"), new BigDecimal("7000")),
                result.stream().map(DashboardPanel.BestSellerProduct::revenue).toList());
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

    private static void awaitComponentCount(java.awt.Container container, int expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            if (container.getComponentCount() == expected) return;
            Thread.sleep(15);
        }
        throw new AssertionError("Dashboard component count did not become " + expected
                + "; actual=" + container.getComponentCount());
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

    private static List<String> labelsNamed(java.awt.Container parent, String name) {
        List<String> labels = new ArrayList<>();
        for (java.awt.Component component : parent.getComponents()) {
            if (component instanceof JLabel label && name.equals(label.getName())) labels.add(label.getText());
            if (component instanceof java.awt.Container child) labels.addAll(labelsNamed(child, name));
        }
        return labels;
    }

    private static final class MemoryStore implements SessionCredentialStore {
        private StoredSession value;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(value); }
        @Override public void write(StoredSession session) { value = session; }
        @Override public void clear() { value = null; }
    }
}
