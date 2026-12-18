package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JTable;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class RiwayatTransaksiPanelTest {
    @Test
    void filtersSingleDateUsingPaymentDateForPaidAndSaleDateForOtherStatuses() {
        LocalDate target = LocalDate.of(2026, 12, 10);
        List<Map<String, Object>> source = List.of(
                transaction(1, "selesai", target.minusDays(1), target),
                transaction(2, "menunggu_pembayaran", target, null),
                transaction(3, "dibatalkan", target, null),
                transaction(4, "selesai", target, target.plusDays(1)));

        List<Map<String, Object>> allStatuses = RiwayatTransaksiPanel.filterTransactions(source, "",
                RiwayatTransaksiPanel.TransactionStatus.ALL, RiwayatTransaksiPanel.FilterDateMode.SINGLE,
                target, target, true);
        List<Map<String, Object>> paidOnly = RiwayatTransaksiPanel.filterTransactions(source, "",
                RiwayatTransaksiPanel.TransactionStatus.PAID, RiwayatTransaksiPanel.FilterDateMode.SINGLE,
                target, target, true);

        assertEquals(List.of(3L, 2L, 1L), ids(allStatuses));
        assertEquals(List.of(1L), ids(paidOnly));
    }

    @Test
    void filtersInclusiveDateRangeAndStatus() {
        LocalDate start = LocalDate.of(2026, 12, 10);
        LocalDate end = start.plusDays(2);
        List<Map<String, Object>> source = List.of(
                transaction(1, "selesai", start, start),
                transaction(2, "menunggu_pembayaran", end, null),
                transaction(3, "dibatalkan", end.plusDays(1), null),
                transaction(4, "selesai", end, end));

        List<Map<String, Object>> allStatuses = RiwayatTransaksiPanel.filterTransactions(source, "",
                RiwayatTransaksiPanel.TransactionStatus.ALL, RiwayatTransaksiPanel.FilterDateMode.RANGE,
                start, end, true);
        List<Map<String, Object>> pendingOnly = RiwayatTransaksiPanel.filterTransactions(source, "",
                RiwayatTransaksiPanel.TransactionStatus.PENDING, RiwayatTransaksiPanel.FilterDateMode.RANGE,
                start, end, true);

        assertEquals(List.of(4L, 2L, 1L), ids(allStatuses));
        assertEquals(List.of(2L), ids(pendingOnly));
    }

    @Test
    void sortsByEffectiveTransactionDateInBothDirections() {
        LocalDate base = LocalDate.of(2026, 12, 10);
        List<Map<String, Object>> source = List.of(
                transaction(1, "selesai", base.plusDays(1), base),
                transaction(2, "menunggu_pembayaran", base.plusDays(1), null),
                transaction(3, "selesai", base.minusDays(1), base.plusDays(2)));

        assertEquals(List.of(3L, 2L, 1L), ids(RiwayatTransaksiPanel.filterTransactions(source, "",
                RiwayatTransaksiPanel.TransactionStatus.ALL, RiwayatTransaksiPanel.FilterDateMode.NONE,
                null, null, true)));
        assertEquals(List.of(1L, 2L, 3L), ids(RiwayatTransaksiPanel.filterTransactions(source, "",
                RiwayatTransaksiPanel.TransactionStatus.ALL, RiwayatTransaksiPanel.FilterDateMode.NONE,
                null, null, false)));
    }

    @Test
    void resetFilterRestoresAllRowsAndDefaultControls() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/penjualan", exchange -> respond(exchange, 200, """
                [
                  {"idPenjualan":1,"tanggalPenjualan":"2026-12-09T10:00:00","namaPegawai":"Ayu","total":12000,"status":"selesai","pembayaran":{"metode":"Tunai","tanggalPembayaran":"2026-12-10T10:00:00","jumlahBayar":12000}},
                  {"idPenjualan":2,"tanggalPenjualan":"2026-12-10T10:05:00","namaPegawai":"Budi","total":15000,"status":"menunggu_pembayaran","pembayaran":null},
                  {"idPenjualan":3,"tanggalPenjualan":"2026-12-10T10:10:00","namaPegawai":"Cici","total":9000,"status":"dibatalkan","pembayaran":null}
                ]
                """));
        server.start();
        try {
            AuthSessionManager session = new AuthSessionManager(new MemoryStore());
            session.acceptLogin(new ApiClient.LoginTokens("access", "refresh", 1, "Ayu", "kasir"));
            ApiClient client = new ApiClient("http://127.0.0.1:" + server.getAddress().getPort(), session);
            AtomicReference<RiwayatTransaksiPanel> panelRef = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> panelRef.set(new RiwayatTransaksiPanel(client)));
            RiwayatTransaksiPanel panel = panelRef.get();
            JTable table = field(panel, "table", JTable.class);
            awaitRows(table, 3);
            SwingUtilities.invokeAndWait(() -> {
                fieldUnchecked(panel, "statusFilter", JComboBox.class).setSelectedItem("Belum Dibayar");
                fieldUnchecked(panel, "applyFilterButton", JButton.class).doClick();
            });
            awaitRows(table, 1);
            SwingUtilities.invokeAndWait(() -> fieldUnchecked(panel, "resetFilterButton", JButton.class).doClick());
            awaitRows(table, 3);
            assertEquals("", swingText(panel, "searchField", JTextField.class));
            assertEquals("Semua Status", swingSelection(panel, "statusFilter", JComboBox.class));
            assertEquals("Semua Tanggal", swingSelection(panel, "dateFilter", JComboBox.class));
            assertEquals("Terbaru ke Terlama", swingSelection(panel, "sortOrder", JComboBox.class));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsPaymentStatusesAndKeepsPaymentMethodsAndNullPaymentsSafe() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/penjualan", exchange -> respond(exchange, 200, """
                [
                  {"idPenjualan":1,"tanggalPenjualan":"2026-12-09T10:00:00","namaPegawai":"Ayu",
                   "total":12000,"status":"selesai","pembayaran":{"metode":"Tunai","tanggalPembayaran":"2026-12-09T10:00:00"}},
                  {"idPenjualan":2,"tanggalPenjualan":"2026-12-09T10:05:00","namaPegawai":"Budi",
                   "total":15000,"status":"selesai","pembayaran":{"metode":"QRIS","tanggalPembayaran":"2026-12-09T10:05:00"}},
                  {"idPenjualan":3,"tanggalPenjualan":"2026-12-09T10:10:00","namaPegawai":"Ayu",
                   "total":9000,"status":"menunggu_pembayaran","detail":[{"namaProduk":"Kopi"},{"namaProduk":"Roti"}],"pembayaran":null},
                  {"idPenjualan":4,"tanggalPenjualan":"2026-12-09T10:15:00","namaPegawai":"Budi",
                   "total":7000,"status":"dibatalkan","pembayaran":null}
                ]
                """));
        server.start();
        try {
            AuthSessionManager session = new AuthSessionManager(new MemoryStore());
            session.acceptLogin(new ApiClient.LoginTokens("access", "refresh", 1, "Ayu", "kasir"));
            ApiClient client = new ApiClient("http://127.0.0.1:" + server.getAddress().getPort(), session);
            AtomicReference<RiwayatTransaksiPanel> panelRef = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> panelRef.set(new RiwayatTransaksiPanel(client)));
            RiwayatTransaksiPanel panel = panelRef.get();
            JTable table = field(panel, "table", JTable.class);
            awaitRows(table, 4);

            assertEquals("Dibatalkan", cell(table, 0, 5));
            assertEquals("Dibatalkan", cell(table, 0, 6));
            assertEquals("Belum Dibayar", cell(table, 1, 5));
            assertEquals("Belum Dibayar", cell(table, 1, 6));
            assertEquals("Kopi, Roti", cell(table, 1, 3));
            assertEquals("Lunas", cell(table, 2, 5));
            assertEquals("QRIS", cell(table, 2, 6));
            assertEquals("Lunas", cell(table, 3, 5));
            assertEquals("Tunai", cell(table, 3, 6));

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> loaded = (List<Map<String, Object>>) field(panel, "transactions", List.class);
            assertEquals("menunggu_pembayaran", loaded.get(2).get("status"), "Nilai status API tetap utuh");
            assertNull(loaded.get(2).get("pembayaran"));
        } finally {
            server.stop(0);
        }
    }

    private static String cell(JTable table, int row, int column) throws Exception {
        AtomicReference<String> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> result.set(table.getValueAt(row, column).toString()));
        return result.get();
    }

    private static List<Long> ids(List<Map<String, Object>> transactions) {
        return transactions.stream().map(item -> ((Number) item.get("idPenjualan")).longValue()).toList();
    }

    private static Map<String, Object> transaction(long id, String status, LocalDate sold, LocalDate paid) {
        Map<String, Object> payment = paid == null ? null : Map.of(
                "metode", "Tunai", "tanggalPembayaran", paid.atTime(12, 0).toString(), "jumlahBayar", 1000);
        Map<String, Object> sale = new LinkedHashMap<>();
        sale.put("idPenjualan", id);
        sale.put("status", status);
        sale.put("tanggalPenjualan", sold.atTime(9, 0).toString());
        sale.put("pembayaran", payment);
        return sale;
    }

    private static String swingText(Object target, String fieldName, Class<? extends JTextField> type)
            throws Exception {
        AtomicReference<String> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> result.set(fieldUnchecked(target, fieldName, type).getText()));
        return result.get();
    }

    private static Object swingSelection(Object target, String fieldName, Class<? extends JComboBox> type)
            throws Exception {
        AtomicReference<Object> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> result.set(fieldUnchecked(target, fieldName, type).getSelectedItem()));
        return result.get();
    }

    private static void awaitRows(JTable table, int expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            AtomicReference<Integer> rows = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> rows.set(table.getRowCount()));
            if (rows.get() == expected) return;
            Thread.sleep(15);
        }
        throw new AssertionError("Riwayat tidak termuat");
    }

    private static <T> T field(Object target, String name, Class<T> type) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(target));
    }

    private static <T> T fieldUnchecked(Object target, String name, Class<T> type) {
        try {
            return field(target, name, type);
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) { output.write(bytes); }
    }

    private static final class MemoryStore implements SessionCredentialStore {
        private StoredSession stored;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(stored); }
        @Override public void write(StoredSession session) { stored = session; }
        @Override public void clear() { stored = null; }
    }
}
