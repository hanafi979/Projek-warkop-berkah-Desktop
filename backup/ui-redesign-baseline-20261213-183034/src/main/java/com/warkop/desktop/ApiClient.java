package com.warkop.desktop;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

public class ApiClient {

    private static final String DEFAULT_BASE_URL = "http://localhost:8080";
    private static final String CONFIGURED_BASE_URL =
            resolveBaseUrl(System.getenv("WARKOP_API_BASE_URL"));
    private final String baseUrl;
    private final HttpClient httpClient;
    private final AuthSessionManager sessionManager;
    private volatile Runnable sessionExpiredHandler = () -> { };
    private final AtomicBoolean sessionExpirySignalled = new AtomicBoolean();

    public ApiClient() {
        this(CONFIGURED_BASE_URL, new AuthSessionManager(new WindowsCredentialStore()));
    }

    ApiClient(String baseUrl, AuthSessionManager sessionManager) {
        this.baseUrl = validateBaseUrl(baseUrl);
        this.sessionManager = sessionManager;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    static String resolveBaseUrl(String configuredBaseUrl) {
        if (configuredBaseUrl == null || configuredBaseUrl.isBlank()) {
            return DEFAULT_BASE_URL;
        }
        return validateBaseUrl(configuredBaseUrl);
    }

    private static String validateBaseUrl(String candidate) {
        if (candidate == null || candidate.isBlank()) {
            throw invalidBaseUrl();
        }

        URI uri;
        try {
            uri = new URI(candidate.trim()).normalize();
        } catch (URISyntaxException invalidUri) {
            throw invalidBaseUrl();
        }

        String scheme = uri.getScheme();
        int port = uri.getPort();
        if (!uri.isAbsolute() || uri.isOpaque()
                || scheme == null
                || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
                || uri.getHost() == null || uri.getHost().isBlank()
                || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null || uri.getRawFragment() != null
                || port == 0 || port > 65535) {
            throw invalidBaseUrl();
        }

        String normalized = uri.toASCIIString();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private static IllegalArgumentException invalidBaseUrl() {
        return new IllegalArgumentException(
                "WARKOP_API_BASE_URL harus berupa URL HTTP/HTTPS yang valid tanpa credential, query, atau fragment.");
    }

    public CompletableFuture<HealthStatus> checkHealth() {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/health"))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    boolean healthy = false;
                    String details = response.body();
                    if (response.statusCode() == 200) {
                        try {
                            healthy = "UP".equals(parseObject(response.body()).get("status"));
                        } catch (RuntimeException invalidResponse) {
                            details = "Respons health API tidak valid.";
                        }
                    }
                    return new HealthStatus(healthy, response.statusCode(), details);
                })
                .exceptionally(error -> new HealthStatus(false, -1, error.getMessage()));
    }

    public CompletableFuture<List<Map<String, Object>>> getProduk() {
        return getJsonList("/api/produk");
    }

    public CompletableFuture<List<Map<String, Object>>> cariProduk(String nama) {
        String encoded = URLEncoder.encode(nama, StandardCharsets.UTF_8);
        return getJsonList("/api/produk/cari?nama=" + encoded);
    }

    public CompletableFuture<List<Map<String, Object>>> getKategori() {
        return getJsonList("/api/kategori");
    }

    public CompletableFuture<Map<String, Object>> getKategori(int id) {
        return getJsonObject("/api/kategori/" + id);
    }

    public CompletableFuture<Map<String, Object>> simpanKategori(Integer id, Map<String, Object> kategori) {
        String path = id == null ? "/api/kategori" : "/api/kategori/" + id;
        String method = id == null ? "POST" : "PUT";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(toJson(kategori)))
                .build();
        return send(request).thenApply(response -> parseObject(response.body()));
    }

    public CompletableFuture<Void> hapusKategori(int id) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/kategori/" + id))
                .timeout(Duration.ofSeconds(10))
                .DELETE()
                .build();
        return send(request).thenApply(response -> null);
    }

    public CompletableFuture<List<Map<String, Object>>> getPegawai() {
        return getJsonList("/api/pegawai");
    }

    public CompletableFuture<Map<String, Object>> getPegawai(int id) {
        return getJsonObject("/api/pegawai/" + id);
    }

    public CompletableFuture<List<Map<String, Object>>> getPegawaiAktif() {
        return getJsonList("/api/pegawai/aktif");
    }

    public CompletableFuture<List<Map<String, Object>>> getPegawaiByPeran(String peran) {
        return getJsonList("/api/pegawai/peran/" + URLEncoder.encode(peran, StandardCharsets.UTF_8));
    }

    public CompletableFuture<Map<String, Object>> simpanPegawai(Integer id, Map<String, Object> pegawai) {
        String path = id == null ? "/api/pegawai" : "/api/pegawai/" + id;
        String method = id == null ? "POST" : "PUT";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(toJson(pegawai)))
                .build();
        return send(request).thenApply(response -> parseObject(response.body()));
    }

    public CompletableFuture<Void> hapusPegawai(int id) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/pegawai/" + id))
                .timeout(Duration.ofSeconds(10))
                .DELETE()
                .build();
        return send(request).thenApply(response -> null);
    }

    public CompletableFuture<Map<String, Object>> simpanPenjualan(Map<String, Object> penjualan) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/penjualan"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(toJson(penjualan)))
                .build();
        return send(request).thenApply(response -> parseObject(response.body()));
    }

    public CompletableFuture<Map<String, Object>> buatPenjualanTertunda(Map<String, Object> penjualan) {
        return postJsonObject("/api/penjualan/tertunda", penjualan, Duration.ofSeconds(20));
    }

    public CompletableFuture<List<Map<String, Object>>> getPenjualanMenungguPembayaran() {
        return getJsonList("/api/penjualan/menunggu-pembayaran");
    }

    public CompletableFuture<Map<String, Object>> konfirmasiPembayaran(long id, String metode) {
        return postJsonObject("/api/penjualan/" + id + "/pembayaran",
                Map.of("metode", metode), Duration.ofSeconds(20));
    }

    public CompletableFuture<Map<String, Object>> batalkanPenjualanTertunda(long id) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/penjualan/" + id + "/pembatalan"))
                .timeout(Duration.ofSeconds(20))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        return send(request).thenApply(response -> parseNullableObject(response.body()));
    }

    private CompletableFuture<Map<String, Object>> postJsonObject(String path, Map<String, Object> body,
            Duration timeout) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(toJson(body)))
                .build();
        return send(request).thenApply(response -> parseNullableObject(response.body()));
    }

    public CompletableFuture<List<Map<String, Object>>> getRiwayatPenjualan() {
        return getJsonList("/api/penjualan");
    }

    public CompletableFuture<Map<String, Object>> getPenjualan(long id) {
        return getJsonObject("/api/penjualan/" + id);
    }

    public CompletableFuture<Map<String, Object>> getDashboardSummary() {
        return getJsonObject("/api/dashboard/summary");
    }

    public CompletableFuture<LaporanPendapatanResponse> getLaporanPendapatanHarian(LocalDate tanggal) {
        if (tanggal == null) throw new IllegalArgumentException("Tanggal laporan wajib diisi.");
        String encodedDate = URLEncoder.encode(tanggal.toString(), StandardCharsets.UTF_8);
        return getJsonObject("/api/laporan/pendapatan/harian?tanggal=" + encodedDate)
                .thenApply(LaporanPendapatanResponse::fromMap);
    }

    public CompletableFuture<LaporanPendapatanResponse> getLaporanPendapatanBulanan(int bulan, int tahun) {
        if (bulan < 1 || bulan > 12) throw new IllegalArgumentException("Bulan laporan harus antara 1 dan 12.");
        if (tahun < 1) throw new IllegalArgumentException("Tahun laporan tidak valid.");
        return getJsonObject("/api/laporan/pendapatan/bulanan?bulan=" + bulan + "&tahun=" + tahun)
                .thenApply(LaporanPendapatanResponse::fromMap);
    }

    public CompletableFuture<Map<String, Object>> simpanProduk(Integer id, Map<String, Object> produk) {
        String path = id == null ? "/api/produk" : "/api/produk/" + id;
        String method = id == null ? "POST" : "PUT";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(toJson(produk)))
                .build();
        return send(request).thenApply(response -> parseObject(response.body()));
    }

    public CompletableFuture<Void> hapusProduk(int id) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/produk/" + id))
                .timeout(Duration.ofSeconds(10))
                .DELETE()
                .build();
        return send(request).thenApply(response -> null);
    }

    private CompletableFuture<List<Map<String, Object>>> getJsonList(String path) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        return send(request).thenApply(response -> parseArray(response.body()));
    }

    private CompletableFuture<Map<String, Object>> getJsonObject(String path) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        return send(request).thenApply(response -> parseObject(response.body()));
    }

    private CompletableFuture<HttpResponse<String>> send(HttpRequest request) {
        String token = sessionManager.accessToken();
        if (token == null || token.isBlank()) {
            return CompletableFuture.failedFuture(new ApiException(401, "Sesi login tidak tersedia."));
        }
        return sendRaw(withBearer(request, token)).thenCompose(response -> {
            if (response.statusCode() != 401) return checked(response);
            return sessionManager.refresh(this::requestRefresh)
                    .thenCompose(tokens -> {
                        if (!"GET".equalsIgnoreCase(request.method())) {
                            return CompletableFuture.failedFuture(new ActionNotRetriedException());
                        }
                        return sendRaw(withBearer(request, tokens.accessToken())).thenCompose(retryResponse -> {
                            if (retryResponse.statusCode() == 401) {
                                return CompletableFuture.failedFuture(new ApiException(401,
                                        "Sesi tidak valid. Silakan login kembali."));
                            }
                            // Preserve authorization and other endpoint errors; they do not invalidate the session.
                            return checked(retryResponse);
                        });
                    })
                    .exceptionallyCompose(error -> {
                        Throwable cause = unwrap(error);
                        if (cause instanceof ActionNotRetriedException) {
                            return CompletableFuture.failedFuture(new ApiException(401,
                                    "Access token diperbarui. Ulangi tindakan secara manual."));
                        }
                        if (cause instanceof ApiException apiError
                                && (apiError.getStatusCode() == 400 || apiError.getStatusCode() == 401)) {
                            expireSession();
                            return CompletableFuture.failedFuture(new ApiException(401,
                                    "Sesi berakhir. Silakan login kembali."));
                        }
                        return CompletableFuture.failedFuture(cause);
                    });
        });
    }

    private void expireSession() {
        sessionManager.clear();
        if (sessionExpirySignalled.compareAndSet(false, true)) sessionExpiredHandler.run();
    }

    private CompletableFuture<HttpResponse<String>> checked(HttpResponse<String> response) {
        try {
            return CompletableFuture.completedFuture(requireSuccess(response));
        } catch (RuntimeException ex) {
            return CompletableFuture.failedFuture(ex);
        }
    }

    private HttpResponse<String> requireSuccess(HttpResponse<String> response) {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new ApiException(response.statusCode(), errorMessage(response.body()));
        }
        return response;
    }

    private CompletableFuture<HttpResponse<String>> sendRaw(HttpRequest request) {
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest withBearer(HttpRequest request, String token) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(request.uri())
                .timeout(request.timeout().orElse(Duration.ofSeconds(10)));
        request.headers().map().forEach((name, values) -> {
            if (!"Authorization".equalsIgnoreCase(name)) values.forEach(value -> builder.header(name, value));
        });
        builder.header("Authorization", "Bearer " + token);
        HttpRequest.BodyPublisher body = request.bodyPublisher().orElse(HttpRequest.BodyPublishers.noBody());
        builder.method(request.method(), body);
        return builder.build();
    }

    public CompletableFuture<LoginIdentity> login(String username, char[] password) {
        String passwordText = new String(password);
        Arrays.fill(password, '\0');
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", passwordText);
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/auth/login"))
                .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(toJson(body))).build();
        return sendRaw(request).thenApply(this::requireSuccess).thenApply(response -> {
            Map<String, Object> result = parseObject(response.body());
            LoginTokens tokens = new LoginTokens(stringValue(result, "accessToken"),
                    stringValue(result, "refreshToken"), integerValue(result, "idPegawai"),
                    stringValue(result, "namaPegawai"), stringValue(result, "peran"));
            if (tokens.accessToken() == null || tokens.refreshToken() == null || tokens.idPegawai() == null) {
                throw new IllegalArgumentException("Respons login API tidak lengkap.");
            }
            sessionManager.acceptLogin(tokens);
            sessionExpirySignalled.set(false);
            return new LoginIdentity(tokens.idPegawai(), tokens.namaPegawai(), tokens.peran());
        });
    }

    public CompletableFuture<Boolean> restoreSession() {
        return sessionManager.restore(this::requestRefresh);
    }

    private CompletableFuture<TokenPair> requestRefresh(String refreshToken) {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/auth/refresh"))
                .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(toJson(Map.of("refreshToken", refreshToken))))
                .build();
        return sendRaw(request).thenApply(this::requireSuccess).thenApply(response -> {
            Map<String, Object> result = parseObject(response.body());
            String access = stringValue(result, "accessToken");
            String refresh = stringValue(result, "refreshToken");
            if (access == null || refresh == null) throw new IllegalArgumentException("Respons refresh API tidak lengkap.");
            return new TokenPair(access, refresh);
        });
    }

    public CompletableFuture<Boolean> logout() {
        String token = sessionManager.accessToken();
        if (token == null || token.isBlank()) {
            sessionManager.clear();
            return CompletableFuture.completedFuture(false);
        }
        CompletableFuture<Boolean> serverResult = requestLogout(token).thenCompose(response -> {
            if (response.statusCode() != 401) {
                return CompletableFuture.completedFuture(isSuccessful(response));
            }
            return sessionManager.refresh(this::requestRefresh)
                    .thenCompose(tokens -> requestLogout(tokens.accessToken()))
                    .thenApply(this::isSuccessful);
        }).exceptionally(error -> false);
        return serverResult.handle((confirmed, error) -> {
            sessionManager.clear();
            return error == null && Boolean.TRUE.equals(confirmed);
        });
    }

    private boolean isSuccessful(HttpResponse<String> response) {
        return response.statusCode() >= 200 && response.statusCode() < 300;
    }

    private CompletableFuture<HttpResponse<String>> requestLogout(String accessToken) {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/auth/logout"))
                .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + accessToken)
                .POST(HttpRequest.BodyPublishers.noBody()).build();
        return sendRaw(request);
    }

    public void setSessionExpiredHandler(Runnable handler) {
        this.sessionExpiredHandler = handler == null ? () -> { } : handler;
    }

    public AuthSessionManager sessionManager() { return sessionManager; }

    private String stringValue(Map<String, Object> data, String key) {
        Object value = data.get(key);
        return value == null ? null : value.toString();
    }

    private Integer integerValue(Map<String, Object> data, String key) {
        Object value = data.get(key);
        if (value instanceof Number number) return number.intValue();
        return value == null ? null : Integer.valueOf(value.toString());
    }

    private Throwable unwrap(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof java.util.concurrent.CompletionException
                || cause instanceof java.util.concurrent.ExecutionException) && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }

    private String errorMessage(String body) {
        try {
            Object message = parseObject(body).get("message");
            if (message != null && !message.toString().isBlank()) {
                return message.toString();
            }
        } catch (RuntimeException ignored) {
            // Respons error mungkin bukan JSON.
        }
        return body == null || body.isBlank() ? "Permintaan ke API gagal." : body;
    }

    private String toJson(Map<String, Object> object) {
        return jsonValue(object);
    }

    private String jsonValue(Object value) {
        if (value == null) return "null";
        if (value instanceof Number || value instanceof Boolean) return value.toString();
        if (value instanceof Map<?, ?> map) {
            StringBuilder json = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) json.append(',');
                first = false;
                json.append('"').append(escape(String.valueOf(entry.getKey()))).append("\":")
                        .append(jsonValue(entry.getValue()));
            }
            return json.append('}').toString();
        }
        if (value instanceof Iterable<?> values) {
            StringBuilder json = new StringBuilder("[");
            boolean first = true;
            for (Object item : values) {
                if (!first) json.append(',');
                first = false;
                json.append(jsonValue(item));
            }
            return json.append(']').toString();
        }
        return '"' + escape(value.toString()) + '"';
    }

    private String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }

    private List<Map<String, Object>> parseArray(String json) {
        Object value = new JsonParser(json).parse();
        if (!(value instanceof List<?> list)) throw new IllegalArgumentException("Format respons API bukan array.");
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> map)) throw new IllegalArgumentException("Format data API tidak valid.");
            Map<String, Object> row = new LinkedHashMap<>();
            map.forEach((key, itemValue) -> row.put(String.valueOf(key), itemValue));
            result.add(row);
        }
        return result;
    }

    private Map<String, Object> parseObject(String json) {
        Object value = new JsonParser(json).parse();
        if (!(value instanceof Map<?, ?> map)) throw new IllegalArgumentException("Format respons API bukan objek.");
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((key, itemValue) -> result.put(String.valueOf(key), itemValue));
        return result;
    }

    private Map<String, Object> parseNullableObject(String json) {
        if (json == null || json.isBlank() || "null".equals(json.trim())) return null;
        return parseObject(json);
    }

    private static final class JsonParser {
        private final String text;
        private int index;

        JsonParser(String text) { this.text = text == null ? "" : text; }

        Object parse() {
            Object value = value();
            whitespace();
            if (index != text.length()) throw error();
            return value;
        }

        private Object value() {
            whitespace();
            if (index >= text.length()) throw error();
            return switch (text.charAt(index)) {
                case '{' -> object();
                case '[' -> array();
                case '"' -> string();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> number();
            };
        }

        private Map<String, Object> object() {
            index++;
            Map<String, Object> result = new LinkedHashMap<>();
            whitespace();
            if (take('}')) return result;
            do {
                whitespace();
                if (index >= text.length() || text.charAt(index) != '"') throw error();
                String key = string();
                whitespace();
                if (!take(':')) throw error();
                result.put(key, value());
                whitespace();
                if (take('}')) return result;
            } while (take(','));
            throw error();
        }

        private List<Object> array() {
            index++;
            List<Object> result = new ArrayList<>();
            whitespace();
            if (take(']')) return result;
            do {
                result.add(value());
                whitespace();
                if (take(']')) return result;
            } while (take(','));
            throw error();
        }

        private String string() {
            index++;
            StringBuilder result = new StringBuilder();
            while (index < text.length()) {
                char c = text.charAt(index++);
                if (c == '"') return result.toString();
                if (c == '\\') {
                    if (index >= text.length()) throw error();
                    char escaped = text.charAt(index++);
                    switch (escaped) {
                        case '"', '\\', '/' -> result.append(escaped);
                        case 'b' -> result.append('\b');
                        case 'f' -> result.append('\f');
                        case 'n' -> result.append('\n');
                        case 'r' -> result.append('\r');
                        case 't' -> result.append('\t');
                        case 'u' -> {
                            if (index + 4 > text.length()) throw error();
                            result.append((char) Integer.parseInt(text.substring(index, index + 4), 16));
                            index += 4;
                        }
                        default -> throw error();
                    }
                } else result.append(c);
            }
            throw error();
        }

        private Object number() {
            int start = index;
            if (peek('-')) index++;
            while (index < text.length() && Character.isDigit(text.charAt(index))) index++;
            if (peek('.')) { index++; while (index < text.length() && Character.isDigit(text.charAt(index))) index++; }
            if (peek('e') || peek('E')) {
                index++;
                if (peek('+') || peek('-')) index++;
                while (index < text.length() && Character.isDigit(text.charAt(index))) index++;
            }
            if (start == index) throw error();
            return new java.math.BigDecimal(text.substring(start, index));
        }

        private Object literal(String literal, Object value) {
            if (!text.startsWith(literal, index)) throw error();
            index += literal.length();
            return value;
        }

        private boolean take(char expected) {
            if (index < text.length() && text.charAt(index) == expected) { index++; return true; }
            return false;
        }

        private boolean peek(char expected) { return index < text.length() && text.charAt(index) == expected; }
        private void whitespace() { while (index < text.length() && Character.isWhitespace(text.charAt(index))) index++; }
        private IllegalArgumentException error() { return new IllegalArgumentException("JSON API tidak valid pada posisi " + index); }
    }

    public static class ApiException extends RuntimeException {
        private final int statusCode;
        public ApiException(int statusCode, String message) { super(message); this.statusCode = statusCode; }
        public int getStatusCode() { return statusCode; }
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    private static final class ActionNotRetriedException extends RuntimeException { }

    public record LoginIdentity(Integer idPegawai, String namaPegawai, String peran) { }
    public record LoginTokens(String accessToken, String refreshToken, Integer idPegawai,
            String namaPegawai, String peran) { }
    public record TokenPair(String accessToken, String refreshToken) { }

    public record HealthStatus(boolean connected, int statusCode, String details) {
    }
}
