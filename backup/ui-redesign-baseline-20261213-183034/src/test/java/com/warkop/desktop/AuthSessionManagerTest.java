package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class AuthSessionManagerTest {
    @Test
    void accessTokenIsNotPartOfPersistedSessionAndRefreshTokenIsStored() {
        MemoryStore store = new MemoryStore();
        AuthSessionManager manager = new AuthSessionManager(store);
        manager.acceptLogin(new ApiClient.LoginTokens("access-A", "refresh-A", 7, "Ayu", "kasir"));

        assertEquals("access-A", manager.accessToken());
        assertEquals("refresh-A", store.value.refreshToken());
        assertEquals("Ayu", store.value.namaPegawai());
        assertEquals("kasir", store.value.peran());
    }

    @Test
    void concurrentRefreshCallsShareOneRotationAndPersistTheReplacement() {
        MemoryStore store = new MemoryStore();
        AuthSessionManager manager = new AuthSessionManager(store);
        manager.acceptLogin(new ApiClient.LoginTokens("access-old", "refresh-old", 7, "Ayu", "kasir"));
        AtomicInteger requests = new AtomicInteger();
        CompletableFuture<ApiClient.TokenPair> pending = new CompletableFuture<>();

        CompletableFuture<ApiClient.TokenPair> first = manager.refresh(token -> {
            assertEquals("refresh-old", token);
            requests.incrementAndGet();
            return pending;
        });
        CompletableFuture<ApiClient.TokenPair> second = manager.refresh(token -> {
            requests.incrementAndGet();
            return CompletableFuture.completedFuture(new ApiClient.TokenPair("wrong", "wrong"));
        });

        assertSame(first, second);
        assertEquals(1, requests.get());
        pending.complete(new ApiClient.TokenPair("access-new", "refresh-new"));
        assertEquals("access-new", first.join().accessToken());
        assertEquals("refresh-new", manager.refreshToken());
        assertEquals("refresh-new", store.value.refreshToken());
    }

    @Test
    void clearRemovesMemoryAndCredentialStoreValues() {
        MemoryStore store = new MemoryStore();
        AuthSessionManager manager = new AuthSessionManager(store);
        manager.acceptLogin(new ApiClient.LoginTokens("access-A", "refresh-A", 7, "Ayu", "kasir"));
        manager.clear();

        assertFalse(manager.isAuthenticated());
        assertNull(manager.refreshToken());
        assertTrue(store.read().isEmpty());
    }

    @Test
    void refreshCompletingAfterLogoutCannotRestoreTheClearedSession() {
        MemoryStore store = new MemoryStore();
        AuthSessionManager manager = new AuthSessionManager(store);
        manager.acceptLogin(new ApiClient.LoginTokens("access-old", "refresh-old", 7, "Ayu", "kasir"));
        CompletableFuture<ApiClient.TokenPair> pending = new CompletableFuture<>();
        CompletableFuture<ApiClient.TokenPair> refresh = manager.refresh(ignored -> pending);

        manager.clear();
        pending.complete(new ApiClient.TokenPair("access-new", "refresh-new"));

        assertThrows(java.util.concurrent.CompletionException.class, refresh::join);
        assertFalse(manager.isAuthenticated());
        assertNull(manager.refreshToken());
        assertTrue(store.read().isEmpty());
    }

    private static final class MemoryStore implements SessionCredentialStore {
        private StoredSession value;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(value); }
        @Override public void write(StoredSession session) { value = session; }
        @Override public void clear() { value = null; }
    }
}
