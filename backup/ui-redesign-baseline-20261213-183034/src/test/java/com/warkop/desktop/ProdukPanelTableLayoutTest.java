package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JTable;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import org.junit.jupiter.api.Test;

class ProdukPanelTableLayoutTest {
    @Test
    void alignsProductHeadersAndCellsAndKeepsColumnsResponsive() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/produk", exchange -> respond(exchange, "[]"));
        server.start();
        try {
            AuthSessionManager session = new AuthSessionManager(new MemoryStore());
            session.acceptLogin(new ApiClient.LoginTokens("access", "refresh", 10, "Admin", "admin"));
            ApiClient client = new ApiClient("http://127.0.0.1:" + server.getAddress().getPort(), session);
            AtomicReference<ProdukPanel> panel = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> panel.set(new ProdukPanel(client)));
            JTable table = field(panel.get(), "table", JTable.class);

            assertEquals(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS, table.getAutoResizeMode());
            assertAlignment(table, 0, SwingConstants.CENTER);
            assertAlignment(table, 1, SwingConstants.CENTER);
            assertAlignment(table, 2, SwingConstants.CENTER);
            assertAlignment(table, 3, SwingConstants.CENTER);
            assertAlignment(table, 4, SwingConstants.CENTER);
            assertAlignment(table, 5, SwingConstants.CENTER);
            for (int column = 0; column < table.getColumnCount(); column++) {
                assertEquals(true, table.getColumnModel().getColumn(column).getPreferredWidth()
                        >= table.getColumnModel().getColumn(column).getMinWidth());
            }
        } finally {
            server.stop(0);
        }
    }

    private static void assertAlignment(JTable table, int index, int expected) {
        DefaultTableCellRenderer cell = (DefaultTableCellRenderer) table.getColumnModel()
                .getColumn(index).getCellRenderer();
        DefaultTableCellRenderer header = (DefaultTableCellRenderer) table.getColumnModel()
                .getColumn(index).getHeaderRenderer();
        JLabel rendered = (JLabel) cell.getTableCellRendererComponent(table, "Aktif", false,
                false, 0, index);
        assertEquals(expected, rendered.getHorizontalAlignment());
        assertEquals(expected, header.getHorizontalAlignment());
    }

    private static <T> T field(Object target, String name, Class<T> type) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(target));
    }

    private static void respond(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, bytes.length);
        try (var output = exchange.getResponseBody()) { output.write(bytes); }
    }

    private static final class MemoryStore implements SessionCredentialStore {
        private StoredSession stored;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(stored); }
        @Override public void write(StoredSession session) { stored = session; }
        @Override public void clear() { stored = null; }
    }
}
