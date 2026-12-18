package com.warkop.desktop;

import java.awt.Component;
import java.util.Locale;
import java.util.List;
import javax.swing.JOptionPane;

/** Client-side role rules for deciding which Desktop UI sections and operations are available. */
public final class RoleAccess {
    public static final String DASHBOARD = "Dashboard";
    public static final String PRODUCTS = "Produk";
    public static final String CATEGORIES = "Kategori";
    public static final String EMPLOYEES = "Pegawai";
    public static final String SALES = "Penjualan";
    public static final String SALES_HISTORY = "Riwayat Transaksi";
    public static final String PENDING_SALES = "Pesanan Belum Dibayar";
    public static final String REVENUE_REPORT = "Laporan";

    private RoleAccess() { }

    public static boolean isAdmin(AuthSessionManager session) {
        return hasRole(session, "admin");
    }

    public static boolean isCashier(AuthSessionManager session) {
        return hasRole(session, "kasir");
    }

    public static boolean canAccessSection(AuthSessionManager session, String section) {
        return visibleSections(session).contains(section);
    }

    public static List<String> visibleSections(AuthSessionManager session) {
        if (isAdmin(session)) {
            return List.of(DASHBOARD, PRODUCTS, CATEGORIES, EMPLOYEES, SALES, PENDING_SALES, SALES_HISTORY,
                    REVENUE_REPORT);
        }
        if (isCashier(session)) {
            return List.of(DASHBOARD, PRODUCTS, CATEGORIES, SALES, PENDING_SALES, SALES_HISTORY);
        }
        return List.of();
    }

    public static boolean canManageProducts(AuthSessionManager session) {
        return isAdmin(session);
    }

    public static boolean canManageCategories(AuthSessionManager session) {
        return isAdmin(session);
    }

    public static boolean canManageEmployees(AuthSessionManager session) {
        return isAdmin(session);
    }

    public static void showDenied(Component parent, String action) {
        JOptionPane.showMessageDialog(parent, "Role Anda tidak diizinkan untuk " + action + ".",
                "Akses ditolak", JOptionPane.WARNING_MESSAGE);
    }

    private static boolean hasRole(AuthSessionManager session, String expected) {
        if (session == null || !session.isAuthenticated() || session.peran() == null) return false;
        return expected.equals(session.peran().trim().toLowerCase(Locale.ROOT));
    }
}
