package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ApiClientPaymentTest {
    @Test
    void transactionDetailUsesAuthenticatedGetAndParsesMultipleProductsForUnpaidOrder() throws Exception {
        List<String> paths = new ArrayList<>();
        HttpServer server = server();
        server.createContext("/api/penjualan/73", exchange -> {
            assertAuthorized(exchange);
            assertEquals("GET", exchange.getRequestMethod());
            paths.add(exchange.getRequestURI().getPath());
            respond(exchange, 200, """
                    {"idPenjualan":73,"namaPegawai":"Sari","tanggalPenjualan":"2026-12-10T10:30:00",
                     "total":42000.00,"status":"menunggu_pembayaran","pembayaran":null,
                     "detail":[{"idProduk":4,"namaProduk":"Kopi Susu","kuantitas":2,
                                "hargaSatuan":15000.00,"subtotal":30000.00},
                               {"idProduk":8,"namaProduk":"Roti Bakar","kuantitas":1,
                                "hargaSatuan":12000.00,"subtotal":12000.00}]}
                    """);
        });
        server.start();
        try {
            Map<String, Object> sale = client(server).getPenjualan(73).join();
            assertEquals(List.of("/api/penjualan/73"), paths);
            assertEquals(73, ((Number) sale.get("idPenjualan")).intValue());
            assertEquals("menunggu_pembayaran", sale.get("status"));
            assertNull(sale.get("pembayaran"));
            assertEquals(2, ((List<?>) sale.get("detail")).size());
            Map<?, ?> first = (Map<?, ?>) ((List<?>) sale.get("detail")).get(0);
            assertEquals("Kopi Susu", first.get("namaProduk"));
            assertEquals(2, ((Number) first.get("kuantitas")).intValue());
            assertEquals("15000.00", first.get("hargaSatuan").toString());
            assertEquals("30000.00", first.get("subtotal").toString());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void pendingOrderOmitsPaymentMethodAndPendingListUsesGetEndpoint() throws Exception {
        List<String> authorizationHeaders = new ArrayList<>();
        List<String> methods = new ArrayList<>();
        List<String> requestBodies = new ArrayList<>();
        HttpServer server = server();
        server.createContext("/api/penjualan/tertunda", exchange -> {
            authorizationHeaders.add(exchange.getRequestHeaders().getFirst("Authorization"));
            methods.add(exchange.getRequestMethod());
            requestBodies.add(readBody(exchange));
            respond(exchange, 201, "{\"idPenjualan\":41}");
        });
        server.createContext("/api/penjualan/menunggu-pembayaran", exchange -> {
            authorizationHeaders.add(exchange.getRequestHeaders().getFirst("Authorization"));
            methods.add(exchange.getRequestMethod());
            respond(exchange, 200, "[{\"idPenjualan\":41,\"status\":\"menunggu_pembayaran\"}]");
        });
        server.start();
        try {
            ApiClient client = client(server);
            Map<String, Object> created = client.buatPenjualanTertunda(pendingOrder()).join();
            assertEquals(41, ((Number) created.get("idPenjualan")).intValue());
            List<Map<String, Object>> pending = client.getPenjualanMenungguPembayaran().join();
            assertEquals(1, pending.size());
            assertEquals(41, ((Number) pending.get(0).get("idPenjualan")).intValue());
            assertEquals(List.of("Bearer access-old", "Bearer access-old"), authorizationHeaders);
            assertEquals(List.of("POST", "GET"), methods);
            String body = requestBodies.get(0);
            assertTrue(body.contains("\"idPegawai\":12"));
            assertTrue(body.contains("\"detail\":[{"));
            assertTrue(body.contains("\"idProduk\":4"));
            assertTrue(body.contains("\"kuantitas\":2"));
            assertFalse(body.contains("\"metode\""));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void paymentConfirmationSendsTunaiAndQrisAndAcceptsNullResponse() throws Exception {
        List<String> bodies = new ArrayList<>();
        HttpServer server = server();
        server.createContext("/api/penjualan/41/pembayaran", exchange -> {
            assertAuthorized(exchange);
            assertEquals("POST", exchange.getRequestMethod());
            bodies.add(readBody(exchange));
            if (bodies.size() == 1) respond(exchange, 200, "{\"idPembayaran\":51,\"metode\":\"Tunai\"}");
            else respond(exchange, 200, "null");
        });
        server.start();
        try {
            ApiClient client = client(server);
            Map<String, Object> cash = client.konfirmasiPembayaran(41, "Tunai").join();
            Map<String, Object> qris = client.konfirmasiPembayaran(41, "QRIS").join();
            assertEquals("Tunai", cash.get("metode"));
            assertNull(qris);
            assertEquals(List.of("{\"metode\":\"Tunai\"}", "{\"metode\":\"QRIS\"}"), bodies);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void cancellationPostsWithoutBodyAndAcceptsNoContentResponse() throws Exception {
        HttpServer server = server();
        server.createContext("/api/penjualan/41/pembatalan", exchange -> {
            assertAuthorized(exchange);
            assertEquals("POST", exchange.getRequestMethod());
            assertEquals("", readBody(exchange));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
        try {
            assertNull(client(server).batalkanPenjualanTertunda(41).join());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void endpointsPreserveBadRequestForbiddenAndConflictErrors() throws Exception {
        HttpServer server = server();
        server.createContext("/api/penjualan/tertunda", exchange -> respond(exchange, 400, "{\"message\":\"detail tidak valid\"}"));
        server.createContext("/api/penjualan/41/pembayaran", exchange -> respond(exchange, 403, "{\"message\":\"akses ditolak\"}"));
        server.createContext("/api/penjualan/41/pembatalan", exchange -> respond(exchange, 409, "{\"message\":\"pesanan sudah diproses\"}"));
        server.start();
        try {
            ApiClient client = client(server);
            assertApiError(400, "detail tidak valid", client.buatPenjualanTertunda(pendingOrder()));
            assertApiError(403, "akses ditolak", client.konfirmasiPembayaran(41, "Tunai"));
            assertApiError(409, "pesanan sudah diproses", client.batalkanPenjualanTertunda(41));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void directCheckoutStillAcceptsTunaiAndQris() throws Exception {
        List<String> bodies = new ArrayList<>();
        HttpServer server = server();
        server.createContext("/api/penjualan", exchange -> {
            assertAuthorized(exchange);
            assertEquals("POST", exchange.getRequestMethod());
            bodies.add(readBody(exchange));
            respond(exchange, 201, "{\"idPenjualan\":" + bodies.size() + "}");
        });
        server.start();
        try {
            ApiClient client = client(server);
            client.simpanPenjualan(directOrder("Tunai")).join();
            client.simpanPenjualan(directOrder("QRIS")).join();
            assertTrue(bodies.get(0).contains("\"metode\":\"Tunai\""));
            assertTrue(bodies.get(1).contains("\"metode\":\"QRIS\""));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void pendingPostIsNotResentAfterUnauthorizedResponseDuringRefresh() throws Exception {
        AtomicInteger postCalls = new AtomicInteger();
        AtomicInteger refreshCalls = new AtomicInteger();
        HttpServer server = server();
        server.createContext("/api/penjualan/tertunda", exchange -> {
            postCalls.incrementAndGet();
            respond(exchange, 401, "{\"message\":\"expired\"}");
        });
        server.createContext("/api/auth/refresh", exchange -> {
            refreshCalls.incrementAndGet();
            respond(exchange, 200, "{\"accessToken\":\"access-new\",\"refreshToken\":\"refresh-new\"}");
        });
        server.start();
        try {
            ApiClient.ApiException error = apiFailure(client(server).buatPenjualanTertunda(pendingOrder()));
            assertEquals(401, error.getStatusCode());
            assertTrue(error.getMessage().contains("Ulangi tindakan secara manual"));
            assertEquals(1, postCalls.get());
            assertEquals(1, refreshCalls.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void pendingPostIsNotRetriedWhenConnectionClosesWithoutAResponse() throws Exception {
        AtomicInteger postCalls = new AtomicInteger();
        HttpServer server = server();
        server.createContext("/api/penjualan/tertunda", exchange -> {
            postCalls.incrementAndGet();
            readBody(exchange);
            exchange.close();
        });
        server.start();
        try {
            CompletionException error = assertThrows(CompletionException.class,
                    () -> client(server).buatPenjualanTertunda(pendingOrder()).join());
            assertTrue(error.getCause() instanceof IOException);
            assertEquals(1, postCalls.get());
        } finally {
            server.stop(0);
        }
    }

    private static Map<String, Object> pendingOrder() {
        return Map.of("idPegawai", 12, "detail", List.of(Map.of("idProduk", 4, "kuantitas", 2)));
    }

    private static Map<String, Object> directOrder(String method) {
        return Map.of("idPegawai", 12, "metode", method,
                "detail", List.of(Map.of("idProduk", 4, "kuantitas", 2)));
    }

    private static HttpServer server() throws IOException {
        return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    private static ApiClient client(HttpServer server) {
        AuthSessionManager session = new AuthSessionManager(new MemoryStore());
        session.acceptLogin(new ApiClient.LoginTokens("access-old", "refresh-old", 12, "Sari", "kasir"));
        return new ApiClient("http://127.0.0.1:" + server.getAddress().getPort(), session);
    }

    private static void assertAuthorized(HttpExchange exchange) {
        assertEquals("Bearer access-old", exchange.getRequestHeaders().getFirst("Authorization"));
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) { output.write(bytes); }
    }

    private static void assertApiError(int status, String message, java.util.concurrent.CompletableFuture<?> call) {
        CompletionException failure = assertThrows(CompletionException.class, call::join);
        assertTrue(failure.getCause() instanceof ApiClient.ApiException);
        ApiClient.ApiException apiError = (ApiClient.ApiException) failure.getCause();
        assertEquals(status, apiError.getStatusCode());
        assertEquals(message, apiError.getMessage());
    }

    private static ApiClient.ApiException apiFailure(java.util.concurrent.CompletableFuture<?> call) {
        CompletionException failure = assertThrows(CompletionException.class, call::join);
        assertTrue(failure.getCause() instanceof ApiClient.ApiException);
        return (ApiClient.ApiException) failure.getCause();
    }

    private static final class MemoryStore implements SessionCredentialStore {
        private StoredSession value;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(value); }
        @Override public void write(StoredSession session) { value = session; }
        @Override public void clear() { value = null; }
    }
}
