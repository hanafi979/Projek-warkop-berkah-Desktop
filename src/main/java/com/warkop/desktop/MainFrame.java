package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Toolkit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JOptionPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public class MainFrame extends JFrame {

    static final int AUTO_REFRESH_INTERVAL_MILLIS = 10_000;

    private static final Color BACKGROUND = UiTheme.BACKGROUND;
    private static final Color TEXT = UiTheme.TEXT;
    private final ApiClient apiClient;
    private final JPanel contentCards = new JPanel(new CardLayout());
    private final Map<String, PageRefresh> pageRefreshes = new LinkedHashMap<>();
    private final ActivePageAutoRefresh autoRefresh = new ActivePageAutoRefresh();
    private CoffeeSidebar sidebar;
    private JPanel contentWrapper;
    private String fullApiStatus = "Memeriksa API…";
    private boolean apiConnected;

    public MainFrame(ApiClient apiClient) {
        super("Warung Kopi Berkah");
        this.apiClient = apiClient;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        configureInitialWindowSize();
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) { autoRefresh.stop(); }
        });
        getContentPane().setLayout(new BorderLayout());
        getContentPane().setBackground(BACKGROUND);
        sidebar = new CoffeeSidebar(apiClient, this::showSection, this::logout);
        contentWrapper = buildContent();
        add(sidebar, BorderLayout.WEST);
        add(contentWrapper, BorderLayout.CENTER);
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent event) { adaptToWindowWidth(); }
        });
        adaptToWindowWidth();
        apiClient.setSessionExpiredHandler(() -> SwingUtilities.invokeLater(() -> {
            autoRefresh.stop();
            dispose();
            new LoginFrame(apiClient).setVisible(true);
        }));
        checkApiHealth();
    }

    private void configureInitialWindowSize() {
        GraphicsConfiguration configuration = getGraphicsConfiguration();
        if (configuration == null) configuration = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getDefaultScreenDevice().getDefaultConfiguration();
        java.awt.Rectangle bounds = configuration.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        int availableWidth = Math.max(360, bounds.width - insets.left - insets.right - 24);
        int availableHeight = Math.max(300, bounds.height - insets.top - insets.bottom - 24);
        setMinimumSize(new Dimension(Math.min(760, availableWidth), Math.min(520, availableHeight)));
        setSize(Math.min(1180, availableWidth), Math.min(760, availableHeight));
    }

    private void adaptToWindowWidth() {
        if (sidebar == null || contentWrapper == null) return;
        int width = getWidth();
        int sidebarWidth = sidebarWidthFor(width);
        sidebar.adaptToWidth(width, sidebarWidth);
        int inset = width < 1000 ? 12 : width < 1350 ? 18 : 26;
        contentWrapper.setBorder(BorderFactory.createEmptyBorder(inset, inset, inset, inset));
        contentWrapper.revalidate();
    }

    static String navigationLabel(String section, int frameWidth) {
        if (frameWidth >= 1200) return section.equals(RoleAccess.SALES) ? "Kasir" : section;
        return switch (section) {
            case RoleAccess.PENDING_SALES -> "Pesanan";
            case RoleAccess.SALES_HISTORY -> "Riwayat";
            case RoleAccess.REVENUE_REPORT -> "Laporan";
            case RoleAccess.CATEGORIES -> "Kategori";
            case RoleAccess.EMPLOYEES -> "Pegawai";
            case RoleAccess.PRODUCTS -> "Produk";
            case RoleAccess.SALES -> "Kasir";
            case RoleAccess.DASHBOARD -> "Dashboard";
            default -> section;
        };
    }

    static int sidebarWidthFor(int frameWidth) {
        if (frameWidth < 900) return 76;
        if (frameWidth < 1200) return 164;
        if (frameWidth < 1450) return 188;
        return 212;
    }

    private void logout() {
        autoRefresh.stop();
        sidebar.setLogoutBusy(true);
        apiClient.logout().whenComplete((confirmed, error) -> SwingUtilities.invokeLater(() -> {
            dispose();
            LoginFrame loginFrame = new LoginFrame(apiClient);
            loginFrame.setVisible(true);
            if (error == null && Boolean.TRUE.equals(confirmed)) {
                JOptionPane.showMessageDialog(loginFrame, "Logout berhasil dikonfirmasi oleh server.",
                        "Logout", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(loginFrame,
                        "Sesi lokal sudah dihapus, tetapi pencabutan sesi server belum terkonfirmasi.",
                        "Logout belum terkonfirmasi", JOptionPane.WARNING_MESSAGE);
            }
        }));
    }

    private JPanel buildContent() {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(BACKGROUND);
        wrapper.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        contentCards.setOpaque(false);
        if (!RoleAccess.canAccessSection(apiClient.sessionManager(), RoleAccess.DASHBOARD)) {
            JLabel denied = new JLabel("Role sesi tidak dikenali. Gunakan Keluar untuk kembali ke login.", SwingConstants.CENTER);
            denied.setForeground(TEXT);
            denied.setFont(new Font("Segoe UI", Font.BOLD, 16));
            wrapper.add(denied, BorderLayout.CENTER);
            return wrapper;
        }
        DashboardPanel dashboard = new DashboardPanel(apiClient);
        contentCards.add(dashboard, RoleAccess.DASHBOARD);
        registerPageRefresh(RoleAccess.DASHBOARD, AUTO_REFRESH_INTERVAL_MILLIS, dashboard::canAutoRefresh, dashboard::refreshAutomatically);
        if (RoleAccess.isAdmin(apiClient.sessionManager())) {
            ProdukPanel products = new ProdukPanel(apiClient);
            contentCards.add(products, RoleAccess.PRODUCTS);
            registerPageRefresh(RoleAccess.PRODUCTS, AUTO_REFRESH_INTERVAL_MILLIS,
                    products::canAutoRefresh, products::refreshAutomatically);
            KategoriPanel categories = new KategoriPanel(apiClient);
            contentCards.add(categories, RoleAccess.CATEGORIES);
            registerPageRefresh(RoleAccess.CATEGORIES, AUTO_REFRESH_INTERVAL_MILLIS,
                    categories::canAutoRefresh, categories::refreshAutomatically);
            PegawaiPanel employees = new PegawaiPanel(apiClient);
            contentCards.add(employees, RoleAccess.EMPLOYEES);
            registerPageRefresh(RoleAccess.EMPLOYEES, AUTO_REFRESH_INTERVAL_MILLIS, employees::canAutoRefresh, employees::refreshAutomatically);
        }
        PenjualanPanel sales = new PenjualanPanel(apiClient);
        contentCards.add(sales, RoleAccess.SALES);
        registerPageRefresh(RoleAccess.SALES, AUTO_REFRESH_INTERVAL_MILLIS, sales::canAutoRefreshProducts, sales::refreshProductsAutomatically);
        PesananBelumDibayarPanel pending = new PesananBelumDibayarPanel(apiClient);
        contentCards.add(pending, RoleAccess.PENDING_SALES);
        registerPageRefresh(RoleAccess.PENDING_SALES, AUTO_REFRESH_INTERVAL_MILLIS, pending::canAutoRefresh, pending::refreshAutomatically);
        RiwayatTransaksiPanel history = new RiwayatTransaksiPanel(apiClient);
        contentCards.add(history, RoleAccess.SALES_HISTORY);
        registerPageRefresh(RoleAccess.SALES_HISTORY, AUTO_REFRESH_INTERVAL_MILLIS, history::canAutoRefresh, history::refreshAutomatically);
        if (RoleAccess.isAdmin(apiClient.sessionManager())) {
            LaporanPendapatanPanel report = new LaporanPendapatanPanel(apiClient);
            contentCards.add(report, RoleAccess.REVENUE_REPORT);
            registerPageRefresh(RoleAccess.REVENUE_REPORT, AUTO_REFRESH_INTERVAL_MILLIS, report::canAutoRefresh, report::refreshAutomatically);
        }
        wrapper.add(contentCards, BorderLayout.CENTER);
        selectNavigation(RoleAccess.DASHBOARD);
        activateAutoRefresh(RoleAccess.DASHBOARD);
        return wrapper;
    }

    private void registerPageRefresh(String section, int intervalMillis, BooleanSupplier allowed,
            Supplier<? extends CompletionStage<?>> refresh) {
        pageRefreshes.put(section, new PageRefresh(intervalMillis, allowed, refresh));
    }

    private void activateAutoRefresh(String section) {
        PageRefresh page = pageRefreshes.get(section);
        if (page == null) {
            autoRefresh.stop();
            return;
        }
        autoRefresh.activate(section, page.intervalMillis(), page.allowed(), page.refresh());
    }

    private void showSection(String section) {
        if (!RoleAccess.canAccessSection(apiClient.sessionManager(), section)) {
            RoleAccess.showDenied(this, "membuka menu " + section);
            return;
        }
        ((CardLayout) contentCards.getLayout()).show(contentCards, section);
        selectNavigation(section);
        activateAutoRefresh(section);
    }

    @Override
    public void dispose() {
        autoRefresh.stop();
        super.dispose();
    }

    private void selectNavigation(String selected) {
        sidebar.setActive(selected);
    }

    private void checkApiHealth() {
        SwingUtilities.invokeLater(() -> {
            sidebar.setApiStatus("Memeriksa API…", false);
        });
        apiClient.checkHealth().thenAccept(status -> SwingUtilities.invokeLater(() -> {
            if (status.connected()) {
                apiConnected = true;
                fullApiStatus = "API Terhubung • HTTP 200";
                sidebar.setApiStatus(fullApiStatus, true);
            } else if (status.statusCode() >= 0) {
                apiConnected = false;
                fullApiStatus = "API Tidak Terhubung • HTTP " + status.statusCode();
                sidebar.setApiStatus(fullApiStatus, false);
            } else {
                apiConnected = false;
                fullApiStatus = "API Tidak Terhubung";
                sidebar.setApiStatus(fullApiStatus, false);
            }
        }));
    }

    private record PageRefresh(int intervalMillis, BooleanSupplier allowed,
            Supplier<? extends CompletionStage<?>> refresh) { }
}
