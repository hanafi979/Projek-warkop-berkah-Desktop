package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class ApiClientAuthTest {
    @Test
    void loginUsesTheBackendJsonFieldNames() throws Exception {
        AtomicReference<String> received = new AtomicReference<>();
        HttpServer server = server();
        server.createContext("/api/auth/login", exchange -> {
            received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 200, """
                    {"accessToken":"access-1","refreshToken":"refresh-1","expires_in":900,
                     "idPegawai":12,"namaPegawai":"Sari","peran":"kasir"}
                    """);
        });
        server.start();
        try {
            MemoryStore store = new MemoryStore();
            ApiClient client = client(server, store);
            ApiClient.LoginIdentity identity = client.login("sari", "secret".toCharArray()).join();
            assertTrue(received.get().contains("\"username\":\"sari\""));
            assertTrue(received.get().contains("\"password\":\"secret\""));
            assertEquals(12, identity.idPegawai());
            assertEquals("Sari", identity.namaPegawai());
            assertEquals("kasir", identity.peran());
            assertEquals("refresh-1", store.value.refreshToken());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void expiredAccessRefreshesOnceAndRetriesOnlyTheGetRequest() throws Exception {
        AtomicInteger refreshCalls = new AtomicInteger();
        AtomicInteger productCalls = new AtomicInteger();
        HttpServer server = server();
        server.createContext("/api/auth/refresh", exchange -> {
            refreshCalls.incrementAndGet();
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(request.contains("\"refreshToken\":\"refresh-old\""));
            respond(exchange, 200, "{\"accessToken\":\"access-new\",\"refreshToken\":\"refresh-new\",\"expires_in\":900}");
        });
        server.createContext("/api/produk", exchange -> {
            productCalls.incrementAndGet();
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            if ("Bearer access-old".equals(authorization)) {
                respond(exchange, 401, "{\"message\":\"expired\"}");
            } else {
                assertEquals("Bearer access-new", authorization);
                respond(exchange, 200, "[]");
            }
        });
        server.start();
        try {
            MemoryStore store = new MemoryStore();
            AuthSessionManager session = new AuthSessionManager(store);
            session.acceptLogin(new ApiClient.LoginTokens("access-old", "refresh-old", 12, "Sari", "kasir"));
            assertTrue(client(server, session).getProduk().join().isEmpty());
            assertEquals(1, refreshCalls.get());
            assertEquals(2, productCalls.get());
            assertEquals("refresh-new", session.refreshToken());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void getForbiddenAfterSuccessfulRefreshPreservesSession() throws Exception {
        AtomicInteger productCalls = new AtomicInteger();
        AtomicInteger expirySignals = new AtomicInteger();
        HttpServer server = server();
        server.createContext("/api/auth/refresh", exchange ->
                respond(exchange, 200, "{\"accessToken\":\"access-new\",\"refreshToken\":\"refresh-new\"}"));
        server.createContext("/api/produk", exchange -> {
            productCalls.incrementAndGet();
            if ("Bearer access-old".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                respond(exchange, 401, "{\"message\":\"expired\"}");
            } else {
                respond(exchange, 403, "{\"message\":\"akses ditolak\"}");
            }
        });
        server.start();
        try {
            MemoryStore store = new MemoryStore();
            AuthSessionManager session = new AuthSessionManager(store);
            session.acceptLogin(new ApiClient.LoginTokens("access-old", "refresh-old", 12, "Sari", "kasir"));
            ApiClient client = client(server, session);
            client.setSessionExpiredHandler(expirySignals::incrementAndGet);

            ApiClient.ApiException error = apiFailure(client.getProduk());

            assertEquals(403, error.getStatusCode());
            assertEquals(2, productCalls.get());
            assertTrue(session.isAuthenticated());
            assertEquals("refresh-new", session.refreshToken());
            assertEquals(0, expirySignals.get());
            assertTrue(store.read().isPresent());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectedRefreshClearsSessionAndSignalsExpiry() throws Exception {
        AtomicInteger productCalls = new AtomicInteger();
        AtomicInteger expirySignals = new AtomicInteger();
        HttpServer server = server();
        server.createContext("/api/auth/refresh", exchange ->
                respond(exchange, 401, "{\"message\":\"refresh tidak valid\"}"));
        server.createContext("/api/produk", exchange -> {
            productCalls.incrementAndGet();
            respond(exchange, 401, "{\"message\":\"expired\"}");
        });
        server.start();
        try {
            MemoryStore store = new MemoryStore();
            AuthSessionManager session = new AuthSessionManager(store);
            session.acceptLogin(new ApiClient.LoginTokens("access-old", "refresh-old", 12, "Sari", "kasir"));
            ApiClient client = client(server, session);
            client.setSessionExpiredHandler(expirySignals::incrementAndGet);

            ApiClient.ApiException error = apiFailure(client.getProduk());

            assertEquals(401, error.getStatusCode());
            assertEquals(1, productCalls.get());
            assertFalse(session.isAuthenticated());
            assertTrue(store.read().isEmpty());
            assertEquals(1, expirySignals.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void nonGetRequestIsNotRetriedAfterAccessTokenRefresh() throws Exception {
        AtomicInteger refreshCalls = new AtomicInteger();
        AtomicInteger saleCalls = new AtomicInteger();
        HttpServer server = server();
        server.createContext("/api/auth/refresh", exchange -> {
            refreshCalls.incrementAndGet();
            respond(exchange, 200, "{\"accessToken\":\"access-new\",\"refreshToken\":\"refresh-new\"}");
        });
        server.createContext("/api/penjualan", exchange -> {
            saleCalls.incrementAndGet();
            respond(exchange, 401, "{\"message\":\"expired\"}");
        });
        server.start();
        try {
            MemoryStore store = new MemoryStore();
            AuthSessionManager session = new AuthSessionManager(store);
            session.acceptLogin(new ApiClient.LoginTokens("access-old", "refresh-old", 12, "Sari", "kasir"));
            ApiClient client = client(server, session);

            ApiClient.ApiException error = apiFailure(
                    client.simpanPenjualan(Map.of("detail", List.of())));

            assertEquals(401, error.getStatusCode());
            assertTrue(error.getMessage().contains("Ulangi tindakan secara manual"));
            assertEquals(1, saleCalls.get());
            assertEquals(1, refreshCalls.get());
            assertTrue(session.isAuthenticated());
            assertEquals("refresh-new", session.refreshToken());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void confirmedLogoutReportsSuccessAndClearsLocalSession() throws Exception {
        HttpServer server = server();
        server.createContext("/api/auth/logout", exchange -> {
            assertEquals("Bearer access-current", exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
        try {
            MemoryStore store = new MemoryStore();
            AuthSessionManager session = new AuthSessionManager(store);
            session.acceptLogin(new ApiClient.LoginTokens("access-current", "refresh-current", 12, "Sari", "kasir"));

            assertTrue(client(server, session).logout().join());
            assertFalse(session.isAuthenticated());
            assertTrue(store.read().isEmpty());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void unavailableLogoutBackendReportsUnconfirmedAndClearsLocalSession() throws Exception {
        HttpServer server = server();
        int port = server.getAddress().getPort();
        server.start();
        server.stop(0);
        try {
            MemoryStore store = new MemoryStore();
            AuthSessionManager session = new AuthSessionManager(store);
            session.acceptLogin(new ApiClient.LoginTokens("access-current", "refresh-current", 12, "Sari", "kasir"));

            assertFalse(new ApiClient("http://127.0.0.1:" + port, session).logout().join());
            assertFalse(session.isAuthenticated());
            assertTrue(store.read().isEmpty());
        } finally {
            server.stop(0);
        }
    }

    private HttpServer server() throws IOException {
        return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    private ApiClient client(HttpServer server, SessionCredentialStore store) {
        return client(server, new AuthSessionManager(store));
    }

    private ApiClient client(HttpServer server, AuthSessionManager manager) {
        return new ApiClient("http://127.0.0.1:" + server.getAddress().getPort(), manager);
    }

    private ApiClient.ApiException apiFailure(java.util.concurrent.CompletableFuture<?> future) {
        CompletionException error = assertThrows(CompletionException.class, future::join);
        assertTrue(error.getCause() instanceof ApiClient.ApiException);
        return (ApiClient.ApiException) error.getCause();
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static final class MemoryStore implements SessionCredentialStore {
        private StoredSession value;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(value); }
        @Override public void write(StoredSession session) { value = session; }
        @Override public void clear() { value = null; }
    }
}
