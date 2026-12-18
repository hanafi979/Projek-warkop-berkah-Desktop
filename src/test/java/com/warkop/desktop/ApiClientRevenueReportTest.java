package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ApiClientRevenueReportTest {
    @Test
    void dailyReportUsesIsoDateParsesAllFieldsAndSendsBearerToken() throws Exception {
        HttpServer server = server();
        server.createContext("/api/laporan/pendapatan/harian", exchange -> {
            assertEquals("GET", exchange.getRequestMethod());
            assertEquals("tanggal=2026-12-10", exchange.getRequestURI().getRawQuery());
            assertEquals("Bearer access-old", exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, 200, """
                    {"periode":"harian","tanggal":"2026-12-10","bulan":null,"tahun":null,
                     "jumlahTransaksi":3,"totalPendapatan":125000.50,"totalTunai":80000.25,
                     "totalQris":45250.25,"rataRataTransaksi":41666.83,"rekapHarian":null}
                    """);
        });
        server.start();
        try {
            LaporanPendapatanResponse report = client(server).getLaporanPendapatanHarian(LocalDate.of(2026, 12, 10)).join();
            assertEquals("harian", report.periode());
            assertEquals(LocalDate.of(2026, 12, 10), report.tanggal());
            assertNull(report.bulan());
            assertNull(report.tahun());
            assertEquals(3L, report.jumlahTransaksi());
            assertMoney("125000.50", report.totalPendapatan());
            assertMoney("80000.25", report.totalTunai());
            assertMoney("45250.25", report.totalQris());
            assertMoney("41666.83", report.rataRataTransaksi());
            assertNull(report.rekapHarian());
        } finally { server.stop(0); }
    }

    @Test
    void monthlyReportParsesDailyRecapAndPermittedNullValues() throws Exception {
        HttpServer server = server();
        server.createContext("/api/laporan/pendapatan/bulanan", exchange -> {
            assertEquals("bulan=12&tahun=2026", exchange.getRequestURI().getRawQuery());
            assertEquals("Bearer access-old", exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, 200, """
                    {"periode":"bulanan","tanggal":null,"bulan":12,"tahun":2026,
                     "jumlahTransaksi":2,"totalPendapatan":50000.00,"totalTunai":20000.00,
                     "totalQris":30000.00,"rataRataTransaksi":25000.00,
                     "rekapHarian":[{"tanggal":"2026-12-02","jumlahTransaksi":2,"totalPendapatan":50000.00}]}
                    """);
        });
        server.start();
        try {
            LaporanPendapatanResponse report = client(server).getLaporanPendapatanBulanan(12, 2026).join();
            assertEquals("bulanan", report.periode());
            assertNull(report.tanggal());
            assertEquals(12, report.bulan());
            assertEquals(2026, report.tahun());
            assertEquals(2L, report.jumlahTransaksi());
            assertMoney("50000.00", report.totalPendapatan());
            assertEquals(1, report.rekapHarian().size());
            RekapPendapatanHarianResponse daily = report.rekapHarian().get(0);
            assertEquals(LocalDate.of(2026, 12, 2), daily.tanggal());
            assertEquals(2L, daily.jumlahTransaksi());
            assertMoney("50000.00", daily.totalPendapatan());
        } finally { server.stop(0); }
    }

    @Test
    void getReportRefreshesAfter401AndRetriesOnlyTheGet() throws Exception {
        AtomicInteger reportCalls = new AtomicInteger();
        AtomicInteger refreshCalls = new AtomicInteger();
        HttpServer server = server();
        server.createContext("/api/laporan/pendapatan/harian", exchange -> {
            int call = reportCalls.incrementAndGet();
            if (call == 1) {
                assertEquals("Bearer access-old", exchange.getRequestHeaders().getFirst("Authorization"));
                respond(exchange, 401, "{\"message\":\"expired\"}");
            } else {
                assertEquals("Bearer access-new", exchange.getRequestHeaders().getFirst("Authorization"));
                respond(exchange, 200, dailyEmpty());
            }
        });
        server.createContext("/api/auth/refresh", exchange -> {
            refreshCalls.incrementAndGet();
            respond(exchange, 200, "{\"accessToken\":\"access-new\",\"refreshToken\":\"refresh-new\"}");
        });
        server.start();
        try {
            LaporanPendapatanResponse response = client(server)
                    .getLaporanPendapatanHarian(LocalDate.of(2026, 12, 10)).join();
            assertEquals(0, response.jumlahTransaksi());
            assertEquals(2, reportCalls.get());
            assertEquals(1, refreshCalls.get());
        } finally { server.stop(0); }
    }

    @Test
    void forbiddenAndApiErrorsPreserveStatusAndMessage() throws Exception {
        HttpServer server = server();
        server.createContext("/api/laporan/pendapatan/harian", exchange -> {
            String date = exchange.getRequestURI().getRawQuery();
            if (date.endsWith("11")) respond(exchange, 403, "{\"message\":\"khusus admin\"}");
            else respond(exchange, 400, "{\"message\":\"tanggal tidak valid\"}");
        });
        server.start();
        try {
            ApiClient client = client(server);
            ApiClient.ApiException forbidden = failure(client.getLaporanPendapatanHarian(LocalDate.of(2026, 12, 11)));
            assertEquals(403, forbidden.getStatusCode());
            assertEquals("khusus admin", forbidden.getMessage());
            ApiClient.ApiException invalid = failure(client.getLaporanPendapatanHarian(LocalDate.of(2026, 12, 10)));
            assertEquals(400, invalid.getStatusCode());
            assertEquals("tanggal tidak valid", invalid.getMessage());
        } finally { server.stop(0); }
    }

    @Test
    void rejectsInvalidLocalParametersBeforeSendingRequest() throws Exception {
        HttpServer server = server();
        server.start();
        try {
            ApiClient client = client(server);
            assertThrows(IllegalArgumentException.class, () -> client.getLaporanPendapatanHarian(null));
            assertThrows(IllegalArgumentException.class, () -> client.getLaporanPendapatanBulanan(13, 2026));
            assertThrows(IllegalArgumentException.class, () -> client.getLaporanPendapatanBulanan(1, 0));
        } finally { server.stop(0); }
    }

    private static String dailyEmpty() {
        return "{\"periode\":\"harian\",\"tanggal\":\"2026-12-10\",\"bulan\":null,\"tahun\":null,"
                + "\"jumlahTransaksi\":0,\"totalPendapatan\":0,\"totalTunai\":0,\"totalQris\":0,"
                + "\"rataRataTransaksi\":0,\"rekapHarian\":null}";
    }

    private static ApiClient client(HttpServer server) {
        AuthSessionManager session = new AuthSessionManager(new MemoryStore());
        session.acceptLogin(new ApiClient.LoginTokens("access-old", "refresh-old", 7, "Admin", "admin"));
        return new ApiClient("http://127.0.0.1:" + server.getAddress().getPort(), session);
    }

    private static HttpServer server() throws IOException {
        return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    private static ApiClient.ApiException failure(java.util.concurrent.CompletableFuture<?> call) {
        CompletionException error = assertThrows(CompletionException.class, call::join);
        assertTrue(error.getCause() instanceof ApiClient.ApiException);
        return (ApiClient.ApiException) error.getCause();
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) { output.write(bytes); }
    }

    private static final class MemoryStore implements SessionCredentialStore {
        private StoredSession value;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(value); }
        @Override public void write(StoredSession session) { value = session; }
        @Override public void clear() { value = null; }
    }
}
