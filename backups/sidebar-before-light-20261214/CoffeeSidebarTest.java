package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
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
        assertNotNull(findText(admin, "WARUNG KOPI"));
        assertNotNull(findText(admin, "BERKAH"));
        assertNotNull(findText(admin, "Warung Kopi Berkah"));
        assertNotNull(findText(admin, "Memeriksa API…"));
        assertNull(findTextContaining(admin, "Shift"));
        assertNull(findTextContaining(admin, "Kasir terbuka"));
        assertNull(findTextContaining(admin, "Profil"));
        JButton active = (JButton) findNamed(admin, "nav-" + RoleAccess.DASHBOARD);
        SwingUtilities.invokeAndWait(() -> admin.setActive(RoleAccess.DASHBOARD));
        assertEquals(UiTheme.BACKGROUND, active.getBackground());

        CoffeeSidebar cashier = create("kasir");
        assertNull(findNamed(cashier, "nav-" + RoleAccess.EMPLOYEES));
        assertNull(findNamed(cashier, "nav-" + RoleAccess.REVENUE_REPORT));
        assertNotNull(findNamed(cashier, "nav-" + RoleAccess.SALES));
    }

    private static CoffeeSidebar create(String role) throws Exception {
        AuthSessionManager session = new AuthSessionManager(new Store());
        session.acceptLogin(new ApiClient.LoginTokens("access", "refresh", 1, "Kasir Uji", role));
        ApiClient client = new ApiClient("http://127.0.0.1:8080", session);
        AtomicReference<CoffeeSidebar> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> result.set(new CoffeeSidebar(client, ignored -> { }, () -> { })));
        return result.get();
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

    private static Component findText(Container root, String text) {
        return findTextRecursive(root, text, false);
    }
    private static Component findTextContaining(Container root, String text) {
        return findTextRecursive(root, text, true);
    }
    private static Component findTextRecursive(Container root, String text, boolean contains) {
        for (Component child : root.getComponents()) {
            if (child instanceof javax.swing.JLabel label
                    && (contains ? label.getText().contains(text) : label.getText().equals(text))) return child;
            if (child instanceof JButton button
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
