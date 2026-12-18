package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class CoffeeSidebarTest {
    @Test
    void sidebarHasNewBrandNavigationAndPinnedFooterWithoutProfileOrShiftCards() throws Exception {
        CoffeeSidebar admin = create("admin");
        assertNotNull(findNamed(admin, "nav-" + RoleAccess.EMPLOYEES));
        assertNotNull(findNamed(admin, "nav-" + RoleAccess.REVENUE_REPORT));
        assertNotNull(findNamed(admin, "sidebar-logout"));
        assertNotNull(findNamed(admin, "sidebar-brand-mark"));
        assertNotNull(findNamed(admin, "sidebar-brand"));
        assertNotNull(findNamed(admin, "sidebar-navigation-scroll"));
        assertNotNull(findNamed(admin, "api-status-card"));
        assertEquals(UiTheme.CARD, admin.getBackground());
        assertNull(findNamed(admin, "sidebar-brand-tagline"));
        assertNotNull(findText(admin, "WARUNG KOPI"));
        assertNotNull(findText(admin, "BERKAH"));
        assertNotNull(findText(admin, "Warung Kopi Berkah"));
        assertNotNull(findText(admin, "Memeriksa API…"));
        assertNull(findTextContaining(admin, "Shift"));
        assertNull(findTextContaining(admin, "Kasir terbuka"));
        assertNull(findTextContaining(admin, "Profil"));
        assertEquals(java.util.List.of(RoleAccess.DASHBOARD, RoleAccess.SALES, RoleAccess.PRODUCTS,
                RoleAccess.CATEGORIES, RoleAccess.PENDING_SALES, RoleAccess.SALES_HISTORY,
                RoleAccess.REVENUE_REPORT, RoleAccess.EMPLOYEES), RoleAccess.visibleSections(
                        createSession("admin")));
        assertEquals(List.of(RoleAccess.DASHBOARD, RoleAccess.SALES, RoleAccess.PRODUCTS,
                RoleAccess.CATEGORIES, RoleAccess.PENDING_SALES, RoleAccess.SALES_HISTORY,
                RoleAccess.REVENUE_REPORT, RoleAccess.EMPLOYEES), navigationOrder(admin));
        JButton active = (JButton) findNamed(admin, "nav-" + RoleAccess.DASHBOARD);
        SwingUtilities.invokeAndWait(() -> admin.setActive(RoleAccess.DASHBOARD));
        assertEquals(UiTheme.PRIMARY, active.getBackground());
        assertEquals(UiTheme.CARD, active.getForeground());
        JButton inactive = (JButton) findNamed(admin, "nav-" + RoleAccess.PRODUCTS);
        assertEquals(UiTheme.TEXT, inactive.getForeground());

        CoffeeSidebar cashier = create("kasir");
        assertNull(findNamed(cashier, "nav-" + RoleAccess.EMPLOYEES));
        assertNull(findNamed(cashier, "nav-" + RoleAccess.REVENUE_REPORT));
        assertNull(findNamed(cashier, "nav-" + RoleAccess.PRODUCTS));
        assertNull(findNamed(cashier, "nav-" + RoleAccess.CATEGORIES));
        assertNotNull(findNamed(cashier, "nav-" + RoleAccess.SALES));
        assertEquals(java.util.List.of(RoleAccess.DASHBOARD, RoleAccess.SALES,
                RoleAccess.PENDING_SALES, RoleAccess.SALES_HISTORY), RoleAccess.visibleSections(
                        createSession("kasir")));
        assertEquals(List.of(RoleAccess.DASHBOARD, RoleAccess.SALES,
                RoleAccess.PENDING_SALES, RoleAccess.SALES_HISTORY), navigationOrder(cashier));
        JButton cashierActive = (JButton) findNamed(cashier, "nav-" + RoleAccess.SALES);
        SwingUtilities.invokeAndWait(() -> cashier.setActive(RoleAccess.SALES));
        assertEquals(UiTheme.PRIMARY, cashierActive.getBackground());
        assertEquals(UiTheme.CARD, cashierActive.getForeground());
    }

    private static CoffeeSidebar create(String role) throws Exception {
        AuthSessionManager session = createSession(role);
        ApiClient client = new ApiClient("http://127.0.0.1:8080", session);
        AtomicReference<CoffeeSidebar> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> result.set(new CoffeeSidebar(client, ignored -> { }, () -> { })));
        return result.get();
    }

    private static AuthSessionManager createSession(String role) {
        AuthSessionManager session = new AuthSessionManager(new Store());
        session.acceptLogin(new ApiClient.LoginTokens("access", "refresh", 1, "Kasir Uji", role));
        return session;
    }

    private static Component findNamed(Container root, String name) {
        if (name.equals(root.getName())) return root;
        for (Component child : root.getComponents()) {
            if (name.equals(child.getName())) return child;
            if (child instanceof Container nested) {
                Component found = findNamed(nested, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static List<String> navigationOrder(CoffeeSidebar sidebar) {
        javax.swing.JScrollPane scroll = (javax.swing.JScrollPane) findNamed(sidebar, "sidebar-navigation-scroll");
        JPanelRows rows = new JPanelRows((Container) scroll.getViewport().getView());
        return rows.names;
    }

    private static final class JPanelRows {
        final List<String> names = new ArrayList<>();
        JPanelRows(Container container) {
            for (Component component : container.getComponents()) {
                if (component instanceof JButton button) names.add(button.getName().substring("nav-".length()));
            }
        }
    }

    private static Component findText(Container root, String text) {
        return findTextRecursive(root, text, false);
    }
    private static Component findTextContaining(Container root, String text) {
        return findTextRecursive(root, text, true);
    }
    private static Component findTextRecursive(Container root, String text, boolean contains) {
        for (Component child : root.getComponents()) {
            if (child instanceof javax.swing.JLabel label
                    && label.getText() != null
                    && (contains ? label.getText().contains(text) : label.getText().equals(text))) return child;
            if (child instanceof JButton button
                    && button.getText() != null
                    && (contains ? button.getText().contains(text) : button.getText().equals(text))) return child;
            if (child instanceof Container nested) {
                Component found = findTextRecursive(nested, text, contains);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static final class Store implements SessionCredentialStore {
        private StoredSession stored;
        @Override public Optional<StoredSession> read() { return Optional.ofNullable(stored); }
        @Override public void write(StoredSession value) { stored = value; }
        @Override public void clear() { stored = null; }
    }
}
