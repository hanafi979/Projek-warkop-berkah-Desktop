package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Toolkit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JOptionPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public class MainFrame extends JFrame {

    static final int AUTO_REFRESH_INTERVAL_MILLIS = 10_000;

    private static final Color NAVY = UiTheme.PRIMARY;
    private static final Color ACCENT_BLUE = UiTheme.COFFEE;
    private static final Color NAV_TEXT = new Color(0x263F35);
    private static final Color COFFEE = UiTheme.COFFEE;
    private static final Color BACKGROUND = UiTheme.BACKGROUND;
    private static final Color TEXT = UiTheme.TEXT;
    private static final Color MUTED = UiTheme.MUTED;
    private final ApiClient apiClient;
    private final JLabel apiStatus = new JLabel("Memeriksa API…");
    private final JPanel contentCards = new JPanel(new CardLayout());
    private final Map<String, JButton> navigationButtons = new LinkedHashMap<>();
    private final Map<String, PageRefresh> pageRefreshes = new LinkedHashMap<>();
    private final ActivePageAutoRefresh autoRefresh = new ActivePageAutoRefresh();
    private final JButton logoutButton = UiTheme.button("Keluar", UiTheme.PRIMARY_HOVER, Color.WHITE);
    private JPanel sidebar;
    private JPanel contentWrapper;

    public MainFrame(ApiClient apiClient) {
        super("Sistem Informasi Warkop");
        this.apiClient = apiClient;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        configureInitialWindowSize();
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) { autoRefresh.stop(); }
        });
        getContentPane().setLayout(new BorderLayout());
        getContentPane().setBackground(BACKGROUND);
        sidebar = buildSidebar();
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
        int sidebarWidth = width < 900 ? 164 : width < 1200 ? 188 : width < 1450 ? 210 : 232;
        sidebar.setPreferredSize(new Dimension(sidebarWidth, 0));
        int inset = width < 1000 ? 12 : width < 1350 ? 18 : 26;
        contentWrapper.setBorder(BorderFactory.createEmptyBorder(inset, inset, inset, inset));
        sidebar.revalidate();
        contentWrapper.revalidate();
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(210, 0));
        sidebar.setBackground(NAVY);
        sidebar.setBorder(BorderFactory.createEmptyBorder(26, 18, 20, 18));

        JPanel brand = new JPanel(new BorderLayout());
        brand.setOpaque(false);
        JLabel mark = new JLabel("WARKOP", SwingConstants.LEFT);
        mark.setForeground(Color.WHITE);
        mark.setFont(new Font("Segoe UI", Font.BOLD, 20));
        brand.setBorder(BorderFactory.createEmptyBorder(0, 0, 24, 0));
        brand.add(mark, BorderLayout.NORTH);
        JPanel menu = new JPanel(new GridLayout(0, 1, 0, 7));
        menu.setOpaque(false);
        for (String item : RoleAccess.visibleSections(apiClient.sessionManager())) {
            JButton button = new JButton("  " + item);
            button.setHorizontalAlignment(SwingConstants.LEFT);
            button.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            button.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 10));
            button.setRolloverEnabled(true);
            UiTheme.styleNavigationButton(button);
            // Set explicit component foreground after helper setup; state updates keep this color.
            button.setForeground(NAV_TEXT);
            button.addActionListener(event -> showSection(item));
            navigationButtons.put(item, button);
            menu.add(button);
        }
        JScrollPane menuScroll = new JScrollPane(menu);
        menuScroll.setBorder(BorderFactory.createEmptyBorder());
        menuScroll.setOpaque(false);
        menuScroll.getViewport().setOpaque(false);
        menuScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        menuScroll.getVerticalScrollBar().setUnitIncrement(18);
        sidebar.add(brand, BorderLayout.NORTH);
        sidebar.add(menuScroll, BorderLayout.CENTER);

        JPanel footerPanel = new JPanel(new BorderLayout(0, 10));
        footerPanel.setOpaque(false);
        JLabel footer = new JLabel("Warkop • Desktop", SwingConstants.LEFT);
        footer.setForeground(new Color(0xD3DCCF));
        footer.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        apiStatus.setFont(new Font("Segoe UI", Font.BOLD, 12));
        apiStatus.setBorder(BorderFactory.createEmptyBorder(7, 0, 7, 0));
        logoutButton.setUI(new BasicButtonUI());
        logoutButton.setForeground(Color.WHITE);
        logoutButton.setBackground(UiTheme.PRIMARY_HOVER);
        logoutButton.setOpaque(true);
        logoutButton.setContentAreaFilled(true);
        logoutButton.setBorderPainted(true);
        logoutButton.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.COFFEE),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        logoutButton.setHorizontalAlignment(SwingConstants.LEFT);
        logoutButton.setPreferredSize(new Dimension(0, 40));
        logoutButton.setRolloverEnabled(true);
        logoutButton.addActionListener(event -> logout());
        footerPanel.add(footer, BorderLayout.NORTH);
        footerPanel.add(apiStatus, BorderLayout.CENTER);
        footerPanel.add(logoutButton, BorderLayout.SOUTH);
        sidebar.add(footerPanel, BorderLayout.SOUTH);
        return sidebar;
    }

    private void logout() {
        autoRefresh.stop();
        logoutButton.setEnabled(false);
        logoutButton.setText("Keluar…");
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
        ProdukPanel products = new ProdukPanel(apiClient);
        contentCards.add(products, RoleAccess.PRODUCTS);
        registerPageRefresh(RoleAccess.PRODUCTS, AUTO_REFRESH_INTERVAL_MILLIS, products::canAutoRefresh, products::refreshAutomatically);
        KategoriPanel categories = new KategoriPanel(apiClient);
        contentCards.add(categories, RoleAccess.CATEGORIES);
        registerPageRefresh(RoleAccess.CATEGORIES, AUTO_REFRESH_INTERVAL_MILLIS, categories::canAutoRefresh, categories::refreshAutomatically);
        if (RoleAccess.isAdmin(apiClient.sessionManager())) {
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
        navigationButtons.forEach((name, button) -> {
            boolean active = name.equals(selected);
            UiTheme.setNavigationActive(button, active);
            button.setFont(new Font("Segoe UI", active ? Font.BOLD : Font.PLAIN, 14));
        });
    }

    private void checkApiHealth() {
        SwingUtilities.invokeLater(() -> {
            apiStatus.setText("Memeriksa API…");
            apiStatus.setForeground(new Color(0xE9D8C8));
        });
        apiClient.checkHealth().thenAccept(status -> SwingUtilities.invokeLater(() -> {
            if (status.connected()) {
                apiStatus.setText("API Terhubung • HTTP 200");
                apiStatus.setForeground(new Color(0xA8D5B5));
            } else if (status.statusCode() >= 0) {
                apiStatus.setText("API Tidak Terhubung • HTTP " + status.statusCode());
                apiStatus.setForeground(new Color(0xF0A097));
            } else {
                apiStatus.setText("API Tidak Terhubung");
                apiStatus.setForeground(new Color(0xF0A097));
            }
        }));
    }

    private record PageRefresh(int intervalMillis, BooleanSupplier allowed,
            Supplier<? extends CompletionStage<?>> refresh) { }
}
