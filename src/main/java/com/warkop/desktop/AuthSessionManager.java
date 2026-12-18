package com.warkop.desktop;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Function;

/** Owns in-memory access credentials and coordinates one refresh rotation at a time. */
public final class AuthSessionManager {
    private final SessionCredentialStore credentialStore;
    private volatile String accessToken;
    private volatile String refreshToken;
    private volatile Integer idPegawai;
    private volatile String namaPegawai;
    private volatile String peran;
    private CompletableFuture<ApiClient.TokenPair> refreshInFlight;
    private long stateVersion;

    public AuthSessionManager(SessionCredentialStore credentialStore) {
        this.credentialStore = credentialStore;
    }

    public synchronized void acceptLogin(ApiClient.LoginTokens tokens) {
        stateVersion++;
        StoredSession stored = new StoredSession(tokens.refreshToken(), tokens.idPegawai(),
                tokens.namaPegawai(), tokens.peran());
        credentialStore.write(stored);
        refreshToken = stored.refreshToken();
        idPegawai = stored.idPegawai();
        namaPegawai = stored.namaPegawai();
        peran = stored.peran();
        accessToken = tokens.accessToken();
    }

    public synchronized Optional<StoredSession> storedSession() {
        return credentialStore.read();
    }

    public synchronized void acceptRestored(StoredSession stored, ApiClient.TokenPair tokens) {
        stateVersion++;
        StoredSession updated = new StoredSession(tokens.refreshToken(), stored.idPegawai(),
                stored.namaPegawai(), stored.peran());
        credentialStore.write(updated);
        refreshToken = updated.refreshToken();
        idPegawai = updated.idPegawai();
        namaPegawai = updated.namaPegawai();
        peran = updated.peran();
        accessToken = tokens.accessToken();
    }

    public String accessToken() { return accessToken; }
    public String refreshToken() { return refreshToken; }
    public Integer idPegawai() { return idPegawai; }
    public String namaPegawai() { return namaPegawai; }
    public String peran() { return peran; }
    public boolean isAuthenticated() { return accessToken != null && !accessToken.isBlank(); }

    public CompletableFuture<ApiClient.TokenPair> refresh(
            Function<String, CompletableFuture<ApiClient.TokenPair>> remoteRefresh) {
        synchronized (this) {
            if (refreshInFlight != null) return refreshInFlight;
            String currentRefresh = refreshToken;
            if (currentRefresh == null || currentRefresh.isBlank()) {
                return CompletableFuture.failedFuture(new IllegalStateException("Sesi tidak tersedia."));
            }
            CompletableFuture<ApiClient.TokenPair> attempt;
            long refreshVersion = stateVersion;
            try {
                attempt = remoteRefresh.apply(currentRefresh).thenApply(tokens -> {
                    synchronized (AuthSessionManager.this) {
                        if (stateVersion != refreshVersion) {
                            throw new IllegalStateException("Sesi berubah saat refresh sedang berlangsung.");
                        }
                        StoredSession updated = new StoredSession(tokens.refreshToken(), idPegawai, namaPegawai, peran);
                        credentialStore.write(updated);
                        refreshToken = tokens.refreshToken();
                        accessToken = tokens.accessToken();
                    }
                    return tokens;
                });
            } catch (RuntimeException ex) {
                return CompletableFuture.failedFuture(ex);
            }
            refreshInFlight = attempt;
            attempt.whenComplete((result, error) -> {
                synchronized (AuthSessionManager.this) {
                    if (refreshInFlight == attempt) refreshInFlight = null;
                }
            });
            return attempt;
        }
    }

    public synchronized void clear() {
        stateVersion++;
        accessToken = null;
        refreshToken = null;
        idPegawai = null;
        namaPegawai = null;
        peran = null;
        refreshInFlight = null;
        credentialStore.clear();
    }

    public CompletableFuture<Boolean> restore(Function<String, CompletableFuture<ApiClient.TokenPair>> remoteRefresh) {
        final StoredSession stored;
        try {
            Optional<StoredSession> found = storedSession();
            if (found.isEmpty()) return CompletableFuture.completedFuture(false);
            stored = found.get();
        } catch (RuntimeException ex) {
            return CompletableFuture.failedFuture(ex);
        }
        return remoteRefresh.apply(stored.refreshToken()).thenApply(tokens -> {
            acceptRestored(stored, tokens);
            return true;
        }).exceptionally(error -> {
            Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            if (cause instanceof ApiClient.ApiException api
                    && (api.getStatusCode() == 400 || api.getStatusCode() == 401)) {
                clear();
                return false;
            }
            throw new CompletionException(cause);
        });
    }
}
