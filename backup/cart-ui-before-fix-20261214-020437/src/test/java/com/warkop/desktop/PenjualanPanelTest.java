package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import org.junit.jupiter.api.Test;

class PenjualanPanelTest {
    @Test
    void liveMenuCatalogFiltersByApiNameAndCategory() throws Exception {
        HttpServer server = server();
        server.createContext("/api/produk", exchange -> respond(exchange, 200,
                "[{\"idProduk\":5,\"namaProduk\":\"Kopi Berkah\",\"namaKategori\":\"Kopi\",\"harga\":12000,\"stok\":8,\"aktif\":true},"
                + "{\"idProduk\":6,\"namaProduk\":\"Teh Melati\",\"namaKategori\":\"Minuman\",\"harga\":8000,\"stok\":4,\"aktif\":true}]"));
        server.start();
        try {
            PenjualanPanel panel = createPanel(server, prompt -> true, ignored -> { });
            await(() -> rowCount(panel, "productTable") == 2);
            assertEquals(2, menuCardCount(panel));
            SwingUtilities.invokeAndWait(() -> readFieldUnchecked(panel, "menuSearch", JTextField.class).setText("teh"));
            await(() -> menuCardCount(panel) == 1);
            SwingUtilities.invokeAndWait(() -> {
                readFieldUnchecked(panel, "menuSearch", JTextField.class).setText("");
                readFieldUnchecked(panel, "categoryFilter", JComboBox.class).setSelectedItem("Kopi");
            });
            await(() -> menuCardCount(panel) == 1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void automaticProductRefreshIsBlockedWhileCartOrCheckoutIsActive() {
        assertFalse(PenjualanPanel.shouldAutoRefreshProducts(false, false));
        assertFalse(PenjualanPanel.shouldAutoRefreshProducts(true, true));
        assertTrue(PenjualanPanel.shouldAutoRefreshProducts(true, false));
    }

    @Test
    void payNowUsesDirectTunaiAndQrisCheckoutAndRequiresManualQrisConfirmation() throws Exception {
        List<String> requestBodies = new ArrayList<>();
        List<String> qrisPrompts = new ArrayList<>();
        List<String> successMessages = new ArrayList<>();
        AtomicInteger saleId = new AtomicInteger(100);
        HttpServer server = server();
        installProducts(server);
        server.createContext("/api/penjualan", exchange -> {
            requestBodies.add(readBody(exchange));
            respond(exchange, 201, "{\"idPenjualan\":" + saleId.incrementAndGet() + ",\"total\":12000}");
        });
        server.start();
        try {
            PenjualanPanel panel = createPanel(server, prompt -> {
                qrisPrompts.add(prompt);
                return true;
            }, successMessages::add);
            await(() -> rowCount(panel, "productTable") == 1);

            addFirstProduct(panel);
            setSelected(panel, "paymentMethod", "Tunai");
            click(panel, "checkoutButton");
            await(() -> successMessages.size() == 1);
            assertTrue(requestBodies.get(0).contains("\"metode\":\"Tunai\""));
            assertEquals(0, rowCount(panel, "cartModel"));

            addFirstProduct(panel);
            setSelected(panel, "paymentMethod", "QRIS");
            click(panel, "checkoutButton");
            await(() -> successMessages.size() == 2);
            assertTrue(requestBodies.get(1).contains("\"metode\":\"QRIS\""));
            assertEquals(1, qrisPrompts.size());
            assertTrue(qrisPrompts.get(0).contains("dana benar-benar diterima"));
            assertTrue(qrisPrompts.get(0).contains("Screenshot bukan verifikasi otomatis"));
            assertEquals(0, rowCount(panel, "cartModel"));
            assertEquals(2, requestBodies.size());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void payLaterUsesPendingEndpointWithoutPaymentMethodAndClearsCartOnlyOnSuccess() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicInteger pendingCalls = new AtomicInteger();
        AtomicReference<String> success = new AtomicReference<>();
        HttpServer server = server();
        installProducts(server);
        server.createContext("/api/penjualan/tertunda", exchange -> {
            pendingCalls.incrementAndGet();
            requestBody.set(readBody(exchange));
            respond(exchange, 201, "{\"idPenjualan\":211,\"total\":12000}");
        });
        server.start();
        try {
            PenjualanPanel panel = createPanel(server, prompt -> true, success::set);
            await(() -> rowCount(panel, "productTable") == 1);
            addFirstProduct(panel);
            setSelected(panel, "saleProcess", "Bayar Belakangan");
            assertFalse(componentEnabled(panel, "paymentMethod"));
            click(panel, "checkoutButton");
            await(() -> success.get() != null);
            assertEquals(1, pendingCalls.get());
            assertFalse(requestBody.get().contains("\"metode\""));
            assertTrue(requestBody.get().contains("\"detail\":[{"));
            assertEquals(0, rowCount(panel, "cartModel"));
            assertTrue(success.get().toLowerCase(Locale.ROOT).contains("menunggu pembayaran"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void api400403And409KeepTheCartAndShowClearFeedbackWithoutResending() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = server();
        installProducts(server);
        server.createContext("/api/penjualan", exchange -> {
            int request = calls.incrementAndGet();
            if (request == 1) respond(exchange, 400, "{\"message\":\"detail tidak valid\"}");
            else if (request == 2) respond(exchange, 403, "{\"message\":\"akses ditolak\"}");
            else respond(exchange, 409, "{\"message\":\"stok berubah\"}");
        });
        server.start();
        try {
            PenjualanPanel panel = createPanel(server, prompt -> true, ignored -> { });
            await(() -> rowCount(panel, "productTable") == 1);
            String[] expected = {"HTTP 400", "tidak memiliki akses", "HTTP 409"};
            for (String feedback : expected) {
                if (rowCount(panel, "cartModel") == 0) addFirstProduct(panel);
                click(panel, "checkoutButton");
                await(() -> feedbackText(panel).contains(feedback));
                assertEquals(1, rowCount(panel, "cartModel"));
            }
            assertEquals(3, calls.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void unknownConnectionResultPreservesCartAndDoesNotRetryPost() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = server();
        installProducts(server);
        server.createContext("/api/penjualan", exchange -> {
            calls.incrementAndGet();
            readBody(exchange);
            exchange.close();
        });
        server.start();
        try {
            PenjualanPanel panel = createPanel(server, prompt -> true, ignored -> { });
            await(() -> rowCount(panel, "productTable") == 1);
            addFirstProduct(panel);
            click(panel, "checkoutButton");
            await(() -> feedbackText(panel).contains("hasil POST belum diketahui"));
            assertEquals(1, rowCount(panel, "cartModel"));
            assertEquals(1, calls.get());
            assertTrue(feedbackText(panel).contains("Riwayat Transaksi"));
        } finally {
            server.stop(0);
        }
    }

    private static PenjualanPanel createPanel(HttpServer server,
            java.util.function.Function<String, Boolean> qrisConfirmation,
            java.util.function.Consumer<String> successNotifier) throws Exception {
        AuthSessionManager session = new AuthSessionManager(new MemoryStore());
        session.acceptLogin(new ApiClient.LoginTokens("access-token", "refresh-token", 8, "Sari", "kasir"));
        ApiClient apiClient = new ApiClient("http://127.0.0.1:" + server.getAddress().getPort(), session);
        AtomicReference<PenjualanPanel> panel = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> panel.set(new PenjualanPanel(apiClient, qrisConfirmation, successNotifier)));
        return panel.get();
    }

    private static void installProducts(HttpServer server) {
        server.createContext("/api/produk", exchange -> respond(exchange, 200,
                "[{\"idProduk\":5,\"namaProduk\":\"Kopi\",\"harga\":12000,\"stok\":8,\"aktif\":true}]"));
    }

    private static void addFirstProduct(PenjualanPanel panel) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JTable table = readFieldUnchecked(panel, "productTable", JTable.class);
            table.setRowSelectionInterval(0, 0);
            readFieldUnchecked(panel, "quantitySpinner", JSpinner.class).setValue(1);
            readFieldUnchecked(panel, "addButton", JButton.class).doClick();
        });
    }

    private static void click(PenjualanPanel panel, String fieldName) throws Exception {
        SwingUtilities.invokeAndWait(() -> readFieldUnchecked(panel, fieldName, JButton.class).doClick());
    }

    private static void setSelected(PenjualanPanel panel, String fieldName, String value) throws Exception {
        SwingUtilities.invokeAndWait(() -> readFieldUnchecked(panel, fieldName, JComboBox.class).setSelectedItem(value));
    }

    private static int rowCount(PenjualanPanel panel, String fieldName) {
        AtomicReference<Integer> result = new AtomicReference<>();
        onEdt(() -> {
            Object target = fieldName.equals("cartModel")
                    ? readFieldUnchecked(panel, fieldName, DefaultTableModel.class)
                    : readFieldUnchecked(panel, fieldName, JTable.class);
            result.set(target instanceof DefaultTableModel model ? model.getRowCount() : ((JTable) target).getRowCount());
        });
        return result.get();
    }

    private static int menuCardCount(PenjualanPanel panel) {
        AtomicReference<Integer> result = new AtomicReference<>();
        onEdt(() -> result.set(readFieldUnchecked(panel, "menuGrid", JPanel.class).getComponentCount()));
        return result.get();
    }

    private static String feedbackText(PenjualanPanel panel) {
        AtomicReference<String> result = new AtomicReference<>();
        onEdt(() -> result.set(readFieldUnchecked(panel, "feedback", JLabel.class).getText()));
        return result.get();
    }

    private static boolean componentEnabled(PenjualanPanel panel, String name) {
        AtomicReference<Boolean> result = new AtomicReference<>();
        onEdt(() -> result.set(readFieldUnchecked(panel, name, JComboBox.class).isEnabled()));
        return result.get();
    }

    private static void onEdt(Runnable action) {
        try {
            if (SwingUtilities.isEventDispatchThread()) action.run();
            else SwingUtilities.invokeAndWait(action);
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(4);
        while (System.nanoTime() < deadline) {
            AtomicReference<Boolean> result = new AtomicReference<>(false);
            SwingUtilities.invokeAndWait(() -> result.set(condition.getAsBoolean()));
            if (result.get()) return;
            Thread.sleep(15);
        }
        throw new AssertionError("Kondisi asinkron PenjualanPanel tidak tercapai sebelum timeout.");
    }

    private static <T> T readField(PenjualanPanel panel, String name, Class<T> type) throws ReflectiveOperationException {
        Field field = PenjualanPanel.class.getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(panel));
    }

    private static <T> T readFieldUnchecked(PenjualanPanel panel, String name, Class<T> type) {
        try { return readField(panel, name, type); }
        catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) { output.write(bytes); }
    }

    private static HttpServer server() throws IOException {
        return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    private static final class MemoryStore implements SessionCredentialStore {
        private StoredSession stored;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(stored); }
        @Override public void write(StoredSession session) { stored = session; }
        @Override public void clear() { stored = null; }
    }
}
