package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RoleAccessTest {
    @Test
    void adminCanOpenEverySectionAndManageEveryResource() {
        AuthSessionManager session = session("admin");

        for (String section : new String[]{RoleAccess.DASHBOARD, RoleAccess.PRODUCTS, RoleAccess.CATEGORIES,
            RoleAccess.EMPLOYEES, RoleAccess.SALES, RoleAccess.PENDING_SALES, RoleAccess.SALES_HISTORY,
            RoleAccess.REVENUE_REPORT}) {
            assertTrue(RoleAccess.canAccessSection(session, section), section);
        }
        assertEquals(List.of(RoleAccess.DASHBOARD, RoleAccess.SALES, RoleAccess.PRODUCTS, RoleAccess.CATEGORIES,
                RoleAccess.PENDING_SALES, RoleAccess.SALES_HISTORY, RoleAccess.REVENUE_REPORT,
                RoleAccess.EMPLOYEES), RoleAccess.visibleSections(session));
        assertTrue(RoleAccess.canManageProducts(session));
        assertTrue(RoleAccess.canManageCategories(session));
        assertTrue(RoleAccess.canManageEmployees(session));
    }

    @Test
    void cashierCanUseOperationalSectionsButCannotOpenEmployeesOrManageCatalog() {
        AuthSessionManager session = session("kasir");

        for (String section : new String[]{RoleAccess.DASHBOARD, RoleAccess.SALES,
            RoleAccess.PENDING_SALES, RoleAccess.SALES_HISTORY}) {
            assertTrue(RoleAccess.canAccessSection(session, section), section);
        }
        assertFalse(RoleAccess.canAccessSection(session, RoleAccess.PRODUCTS));
        assertFalse(RoleAccess.canAccessSection(session, RoleAccess.CATEGORIES));
        assertFalse(RoleAccess.canAccessSection(session, RoleAccess.EMPLOYEES));
        assertFalse(RoleAccess.canAccessSection(session, RoleAccess.REVENUE_REPORT));
        assertEquals(List.of(RoleAccess.DASHBOARD, RoleAccess.SALES,
                RoleAccess.PENDING_SALES, RoleAccess.SALES_HISTORY), RoleAccess.visibleSections(session));
        assertFalse(RoleAccess.canManageProducts(session));
        assertFalse(RoleAccess.canManageCategories(session));
        assertFalse(RoleAccess.canManageEmployees(session));
    }

    @Test
    void adminMenuOrderPlacesCashierImmediatelyAfterDashboard() {
        assertEquals(List.of(RoleAccess.DASHBOARD, RoleAccess.SALES, RoleAccess.PRODUCTS, RoleAccess.CATEGORIES,
                RoleAccess.PENDING_SALES, RoleAccess.SALES_HISTORY, RoleAccess.REVENUE_REPORT,
                RoleAccess.EMPLOYEES), RoleAccess.visibleSections(session("admin")));
    }

    @Test
    void roleComparisonIsCaseInsensitiveButUnknownAndUnauthenticatedSessionsAreDenied() {
        assertTrue(RoleAccess.canAccessSection(session("ADMIN"), RoleAccess.EMPLOYEES));
        AuthSessionManager unknown = session("supervisor");
        assertFalse(RoleAccess.canAccessSection(unknown, RoleAccess.DASHBOARD));
        assertFalse(RoleAccess.canAccessSection(unknown, RoleAccess.PRODUCTS));
        assertFalse(RoleAccess.canAccessSection(session("kasir"), "Unknown"));
        assertFalse(RoleAccess.canAccessSection(new AuthSessionManager(new MemoryStore()), RoleAccess.DASHBOARD));
    }

    @Test
    void cashierCannotConstructPegawaiPanelDirectly() {
        AuthSessionManager session = session("kasir");
        ApiClient apiClient = new ApiClient("http://127.0.0.1:1", session);

        assertThrows(SecurityException.class, () -> new PegawaiPanel(apiClient));
    }

    private AuthSessionManager session(String role) {
        AuthSessionManager session = new AuthSessionManager(new MemoryStore());
        session.acceptLogin(new ApiClient.LoginTokens("access", "refresh", 1, "Pengguna", role));
        return session;
    }

    private static final class MemoryStore implements SessionCredentialStore {
        private StoredSession stored;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(stored); }
        @Override public void write(StoredSession session) { stored = session; }
        @Override public void clear() { stored = null; }
    }
}
