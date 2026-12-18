package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Field;
import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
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
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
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
            SwingUtilities.invokeAndWait(() -> readFieldUnchecked(panel, "menuSearch", JTextField.class).setText(""));
            clickNamed(panel, "category-chip-Kopi");
            await(() -> menuCardCount(panel) == 1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void apiMenuCartShowsEveryLineAndQuantityRemoveActionsUpdateOnlyTheirItemAndTotals() throws Exception {
        HttpServer server = server();
        server.createContext("/api/produk", exchange -> respond(exchange, 200,
                "[{\"idProduk\":5,\"namaProduk\":\"Kopi Hitam\",\"namaKategori\":\"Kopi\",\"harga\":15000,\"stok\":5,\"aktif\":true},"
                + "{\"idProduk\":6,\"namaProduk\":\"Kentang Goreng\",\"namaKategori\":\"Makanan\",\"harga\":15000,\"stok\":4,\"aktif\":true}]"));
        server.start();
        try {
            PenjualanPanel panel = createPanel(server, prompt -> true, ignored -> { });
            await(() -> rowCount(panel, "productTable") == 2);

            addFromMenuCard(panel, 5);
            addFromMenuCard(panel, 6);
            await(() -> rowCount(panel, "cartModel") == 2);
            assertCartItemsHaveRenderableBounds(panel);
            assertEquals("30.000", totalText(panel).replaceAll("[^0-9.]", ""));
            assertEquals("2 item", labelText(panel, "cartCountLabel"));
            assertTrue(labelText(panel, "subtotalLabel").contains("30.000"));
            assertEquals("Kopi Hitam", cartValue(panel, 5, 1));
            assertEquals("Kentang Goreng", cartValue(panel, 6, 1));
            assertTrue(cartValue(panel, 5, 2).toString().contains("15.000"));
            assertEquals(1, cartValue(panel, 5, 3));
            assertTrue(cartValue(panel, 5, 4).toString().contains("15.000"));
            assertTrue(findNamed(panel, "cart-item-name-5") instanceof JTextArea);
            assertTrue(findNamed(panel, "cart-remove-5") instanceof JButton);
            assertTrue(findNamed(panel, "cart-quantity-increase-5") instanceof JButton);
            assertFalse(componentEnabledButton(panel, "removeCartButton"));

            click(panel, "removeCartButton");
            assertEquals(2, rowCount(panel, "cartModel"), "Tanpa baris terpilih, hapus global tidak boleh menghapus item.");

            clickNamed(panel, "cart-quantity-increase-5");
            assertEquals(2, cartValue(panel, 5, 3));
            assertTrue(totalText(panel).contains("45.000"));
            clickNamed(panel, "cart-quantity-decrease-5");
            assertEquals(1, cartValue(panel, 5, 3));
            assertTrue(totalText(panel).contains("30.000"));

            selectCartItemByName(panel, 6);
            assertTrue(componentEnabledButton(panel, "removeCartButton"));
            click(panel, "removeCartButton");
            assertEquals(1, rowCount(panel, "cartModel"));
            assertEquals("Kopi Hitam", cartValue(panel, 5, 1));
            assertTrue(totalText(panel).contains("15.000"));

            addFromMenuCard(panel, 6);
            clickNamed(panel, "cart-remove-6");
            assertEquals(1, rowCount(panel, "cartModel"));
            assertEquals("Kopi Hitam", cartValue(panel, 5, 1));
            assertTrue(totalText(panel).contains("15.000"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void cashierUsesThreeColumnCatalogAndVisibleTunaiQrisChoices() throws Exception {
        HttpServer server = server();
        server.createContext("/api/produk", exchange -> respond(exchange, 200,
                "[{\"idProduk\":1,\"namaProduk\":\"Kopi A\",\"harga\":1000,\"stok\":5,\"aktif\":true},"
                + "{\"idProduk\":2,\"namaProduk\":\"Kopi B\",\"harga\":2000,\"stok\":5,\"aktif\":true},"
                + "{\"idProduk\":3,\"namaProduk\":\"Kopi C\",\"harga\":3000,\"stok\":5,\"aktif\":true}]"));
        server.start();
        try {
            PenjualanPanel panel = createPanel(server, prompt -> true, ignored -> { });
            await(() -> menuCardCount(panel) == 3);
            AtomicReference<Integer> catalogWidth = new AtomicReference<>(0);
            AtomicReference<Integer> menuGridWidth = new AtomicReference<>(0);
            onEdt(() -> {
                JPanel workspace = (JPanel) findNamed(panel, "cashier-catalog-panel").getParent();
                workspace.setSize(1000, 650);
                workspace.doLayout();
                JPanel catalog = (JPanel) findNamed(panel, "cashier-catalog-panel");
                catalogWidth.set(catalog.getWidth());
                layoutRecursively(catalog);
                menuGridWidth.set(readFieldUnchecked(panel, "menuGrid", JPanel.class).getWidth());
                assertTrue(findNamed(panel, "menu-add-1") instanceof JButton);
                JToggleButton cash = readFieldUnchecked(panel, "cashPayment", JToggleButton.class);
                JToggleButton qris = readFieldUnchecked(panel, "qrisPayment", JToggleButton.class);
                assertTrue(cash.isVisible() && qris.isVisible());
                assertTrue(cash.isSelected());
                qris.doClick();
                assertTrue(qris.isSelected());
                assertEquals("QRIS", readFieldUnchecked(panel, "paymentMethod", JComboBox.class).getSelectedItem());
            });
            assertTrue(catalogWidth.get() >= 570,
                    "On a wide cashier viewport the left menu must have room for three compact cards.");
            assertTrue(menuGridWidth.get() >= 534,
                    "The catalog viewport width must permit three 170px cards and their gaps.");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void cartCardIsCompactAndPaymentControlsFitBesideCatalog() throws Exception {
        HttpServer server = server();
        server.createContext("/api/produk", exchange -> respond(exchange, 200,
                "[{\"idProduk\":1,\"namaProduk\":\"Kopi A\",\"harga\":1000,\"stok\":5,\"aktif\":true},"
                + "{\"idProduk\":2,\"namaProduk\":\"Kopi B\",\"harga\":2000,\"stok\":5,\"aktif\":true},"
                + "{\"idProduk\":3,\"namaProduk\":\"Kopi C\",\"harga\":3000,\"stok\":5,\"aktif\":true},"
                + "{\"idProduk\":4,\"namaProduk\":\"Kopi D\",\"harga\":4000,\"stok\":5,\"aktif\":true}]"));
        server.start();
        try {
            PenjualanPanel panel = createPanel(server, prompt -> true, ignored -> { });
            await(() -> menuCardCount(panel) == 4);
            AtomicReference<Integer> workspaceHeight = new AtomicReference<>(0);
            AtomicReference<Integer> catalogWidth = new AtomicReference<>(0);
            AtomicReference<Integer> cartWidth = new AtomicReference<>(0);
            AtomicReference<Integer> emptyHeight = new AtomicReference<>(0);
            AtomicReference<Boolean> checkoutInsideCard = new AtomicReference<>(false);
            onEdt(() -> {
                JPanel workspace = (JPanel) findNamed(panel, "cashier-catalog-panel").getParent();
                workspace.setSize(1400, 570);
                layoutRecursively(workspace);
                Component catalog = findNamed(panel, "cashier-catalog-panel");
                Component cart = findNamed(panel, "cashier-cart-panel");
                workspaceHeight.set(workspace.getHeight());
                catalogWidth.set(catalog.getWidth());
                cartWidth.set(cart.getWidth());
                emptyHeight.set(cart.getHeight());
                JScrollPane list = readFieldUnchecked(panel, "cartItemsScroll", JScrollPane.class);
                assertEquals(68, list.getPreferredSize().height,
                        "Empty cart should fit its two-line message without a tall viewport.");
            });
            double ratio = catalogWidth.get() / (double) (catalogWidth.get() + cartWidth.get());
            assertTrue(ratio >= 0.68 && ratio <= 0.70,
                    "Wide cashier layout must allocate about 69% to catalog, got " + ratio);
            assertTrue(emptyHeight.get() < workspaceHeight.get(),
                    "The empty cart card should not stretch to the full catalog height.");

            addFromMenuCard(panel, 1);
            addFromMenuCard(panel, 2);
            onEdt(() -> {
                JPanel workspace = (JPanel) findNamed(panel, "cashier-catalog-panel").getParent();
                workspace.setSize(1400, 570);
                layoutRecursively(workspace);
                JScrollPane list = readFieldUnchecked(panel, "cartItemsScroll", JScrollPane.class);
                assertEquals(184, list.getPreferredSize().height,
                        "Two compact lines should fit without turning the whole card into a scroll area.");
                JPanel cart = (JPanel) findNamed(panel, "cashier-cart-panel");
                JButton checkout = readFieldUnchecked(panel, "checkoutButton", JButton.class);
                Point checkoutBottom = SwingUtilities.convertPoint(checkout,
                        0, checkout.getHeight(), cart);
                checkoutInsideCard.set(checkoutBottom.y <= cart.getHeight() && checkout.getHeight() > 0);
                assertTrue(readFieldUnchecked(panel, "cashPayment", JToggleButton.class).isVisible());
                assertTrue(readFieldUnchecked(panel, "qrisPayment", JToggleButton.class).isVisible());
            });
            assertTrue(checkoutInsideCard.get(), "Primary payment action must fit inside the cart card.");

            addFromMenuCard(panel, 3);
            addFromMenuCard(panel, 4);
            onEdt(() -> {
                JScrollPane list = readFieldUnchecked(panel, "cartItemsScroll", JScrollPane.class);
                assertEquals(184, list.getPreferredSize().height,
                        "Long carts should scroll internally instead of stretching the whole panel.");
                assertTrue(list.getVerticalScrollBarPolicy() == JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
            });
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

    private static void addFromMenuCard(PenjualanPanel panel, int id) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Component button = findNamed(panel, "menu-add-" + id);
            assertTrue(button instanceof JButton, "API-backed menu card should expose an add button for product " + id);
            ((JButton) button).doClick();
        });
    }

    private static void clickNamed(PenjualanPanel panel, String name) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Component target = findNamed(panel, name);
            assertTrue(target instanceof JButton, "Expected button " + name);
            ((JButton) target).doClick();
        });
    }

    private static void selectCartItemByName(PenjualanPanel panel, int id) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Component target = findNamed(panel, "cart-item-name-" + id);
            assertTrue(target instanceof JTextArea);
            target.dispatchEvent(new java.awt.event.MouseEvent(target,
                    java.awt.event.MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                    2, 2, 1, false));
        });
    }

    private static Component findNamed(PenjualanPanel panel, String name) {
        AtomicReference<Component> result = new AtomicReference<>();
        onEdt(() -> result.set(findNamedRecursive(panel, name)));
        return result.get();
    }

    private static Component findNamedRecursive(Component root, String name) {
        if (name.equals(root.getName())) return root;
        if (root instanceof java.awt.Container container) {
            for (Component child : container.getComponents()) {
                Component match = findNamedRecursive(child, name);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static Object cartValue(PenjualanPanel panel, int id, int column) {
        AtomicReference<Object> result = new AtomicReference<>();
        onEdt(() -> {
            DefaultTableModel model = readFieldUnchecked(panel, "cartModel", DefaultTableModel.class);
            for (int row = 0; row < model.getRowCount(); row++) {
                if (Integer.valueOf(id).equals(model.getValueAt(row, 0))) {
                    result.set(model.getValueAt(row, column));
                    return;
                }
            }
        });
        return result.get();
    }

    private static String totalText(PenjualanPanel panel) {
        AtomicReference<String> result = new AtomicReference<>();
        onEdt(() -> result.set(readFieldUnchecked(panel, "totalLabel", JLabel.class).getText()));
        return result.get();
    }

    private static String labelText(PenjualanPanel panel, String fieldName) {
        AtomicReference<String> result = new AtomicReference<>();
        onEdt(() -> result.set(readFieldUnchecked(panel, fieldName, JLabel.class).getText()));
        return result.get();
    }

    private static boolean componentEnabledButton(PenjualanPanel panel, String name) {
        AtomicReference<Boolean> result = new AtomicReference<>();
        onEdt(() -> result.set(readFieldUnchecked(panel, name, JButton.class).isEnabled()));
        return result.get();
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

    private static void assertCartItemsHaveRenderableBounds(PenjualanPanel panel) {
        AtomicReference<String> dimensions = new AtomicReference<>();
        onEdt(() -> {
            panel.setSize(1100, 720);
            layoutRecursively(panel);
            layoutRecursively(panel);
            JPanel items = readFieldUnchecked(panel, "cartItemsPanel", JPanel.class);
            Component first = items.getComponent(0);
            javax.swing.JViewport viewport = (javax.swing.JViewport) items.getParent();
            Component cartCard = findNamed(panel, "cashier-cart-panel");
            String cartChildren = cartCard instanceof Container container
                    ? java.util.Arrays.stream(container.getComponents()).map(c -> c.getName() + ":" + c.getBounds())
                            .collect(java.util.stream.Collectors.joining(";")) : "";
            dimensions.set("items=" + items.getBounds() + ",viewport=" + items.getParent().getBounds()
                    + ",line=" + first.getBounds() + ",lineVisible=" + first.isVisible()
                    + ",cart=" + (cartCard == null ? null : cartCard.getBounds()) + ",children=" + cartChildren);
            assertTrue(first.isVisible() && first.getWidth() > 0 && first.getHeight() > 0,
                    "Rincian keranjang ada di model tetapi tidak memperoleh area gambar: " + dimensions.get());
            assertTrue(viewport.getExtentSize().height > 0,
                    "Viewport keranjang kolaps/negatif dan tidak dapat menampilkan baris: " + dimensions.get());
            assertTrue(viewport.getViewRect().intersects(first.getBounds()),
                    "Baris pertama tidak berada di area scroll yang terlihat: " + dimensions.get());
        });
    }

    private static void layoutRecursively(Component component) {
        if (!(component instanceof Container container)) return;
        container.doLayout();
        for (Component child : container.getComponents()) layoutRecursively(child);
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
