package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class ApiClientHealthTest {
    @Test
    void onlyHttp200WithUpStatusIsConnected() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        AtomicReference<String> response = new AtomicReference<>("{\"status\":\"UP\"}");
        AtomicInteger statusCode = new AtomicInteger(200);
        server.createContext("/api/health", exchange -> {
            byte[] body = response.get().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(statusCode.get(), body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.start();
        try {
            ApiClient client = new ApiClient("http://localhost:" + server.getAddress().getPort(),
                    new AuthSessionManager(new MemoryStore()));
            assertTrue(client.checkHealth().join().connected());
            response.set("not-json");
            assertFalse(client.checkHealth().join().connected());
            response.set("{\"status\":\"DOWN\"}");
            assertFalse(client.checkHealth().join().connected());
            response.set("{\"status\":\"UP\"}");
            statusCode.set(503);
            assertFalse(client.checkHealth().join().connected());
        } finally {
            server.stop(0);
        }
    }

    private static final class MemoryStore implements SessionCredentialStore {
        @Override public Optional<StoredSession> read() { return Optional.empty(); }
        @Override public void write(StoredSession session) { }
        @Override public void clear() { }
    }
}
