package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class PesananBelumDibayarPanelTest {
    @Test
    void loadsAndFormatsPendingOrderFromAuthenticatedApi() throws Exception {
        HttpServer server = server();
        server.createContext("/api/penjualan/menunggu-pembayaran", exchange -> {
            assertEquals("GET", exchange.getRequestMethod());
            assertEquals("Bearer access-token", exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, 200, """
                    [{"idPenjualan":41,"namaPegawai":"Sari","tanggalPenjualan":"2025-12-09T14:30:00",
                      "total":45000.00,"status":"menunggu_pembayaran","pembayaran":null,
                      "detail":[{"namaProduk":"Kopi Susu"},{"namaProduk":"Kentang Goreng"}]}]
                    """);
        });
        server.start();
        try {
            PesananBelumDibayarPanel panel = createPanel(server);
            awaitFeedback(panel, "1 pesanan menunggu pembayaran.");
            JTable table = field(panel, "table", JTable.class);
            assertEquals(1, table.getRowCount());
            assertEquals(41, ((Number) table.getValueAt(0, 0)).intValue());
            assertTrue(table.getValueAt(0, 1).toString().contains("2025"));
            assertEquals("Sari", table.getValueAt(0, 2));
            assertEquals("Kopi Susu, Kentang Goreng", table.getValueAt(0, 3));
            assertTrue(table.getValueAt(0, 4).toString().contains("45.000"));
            assertEquals("Menunggu Pembayaran", table.getValueAt(0, 5));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void showsClearEmptyStateWhenThereAreNoPendingOrders() throws Exception {
        HttpServer server = server();
        server.createContext("/api/penjualan/menunggu-pembayaran", exchange -> respond(exchange, 200, "[]"));
        server.start();
        try {
            PesananBelumDibayarPanel panel = createPanel(server);
            awaitFeedback(panel, "Belum ada pesanan yang menunggu pembayaran.");
            assertEquals(0, field(panel, "table", JTable.class).getRowCount());
            assertEquals("Belum ada pesanan yang menunggu pembayaran.",
                    field(panel, "feedback", JLabel.class).getText());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void missingOrderDetailsAreDisplayedAsDash() throws Exception {
        HttpServer server = server();
        server.createContext("/api/penjualan/menunggu-pembayaran", exchange -> respond(exchange, 200,
                "[{\"idPenjualan\":42,\"namaPegawai\":\"Sari\",\"tanggalPenjualan\":\"2025-12-09T14:30:00\","
                + "\"total\":1000,\"status\":\"menunggu_pembayaran\",\"pembayaran\":null}]"));
        server.start();
        try {
            PesananBelumDibayarPanel panel = createPanel(server);
            awaitFeedback(panel, "1 pesanan menunggu pembayaran.");
            JTable table = field(panel, "table", JTable.class);
            assertEquals("-", table.getValueAt(0, 3));
        } finally {
            server.stop(0);
        }
    }

    private static PesananBelumDibayarPanel createPanel(HttpServer server) throws Exception {
        AuthSessionManager session = new AuthSessionManager(new MemoryStore());
        session.acceptLogin(new ApiClient.LoginTokens("access-token", "refresh-token", 8, "Sari", "kasir"));
        ApiClient client = new ApiClient("http://127.0.0.1:" + server.getAddress().getPort(), session);
        AtomicReference<PesananBelumDibayarPanel> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> result.set(new PesananBelumDibayarPanel(client)));
        return result.get();
    }

    private static void awaitFeedback(PesananBelumDibayarPanel panel, String expected) throws Exception {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            AtomicReference<String> current = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> current.set(fieldUnchecked(panel, "feedback", JLabel.class).getText()));
            if (expected.equals(current.get())) return;
            Thread.sleep(15);
        }
        throw new AssertionError("Feedback tidak berubah ke: " + expected);
    }

    private static <T> T field(Object target, String name, Class<T> type) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(target));
    }

    private static <T> T fieldUnchecked(Object target, String name, Class<T> type) {
        try { return field(target, name, type); }
        catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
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
        private StoredSession stored;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(stored); }
        @Override public void write(StoredSession session) { stored = session; }
        @Override public void clear() { stored = null; }
    }
}
