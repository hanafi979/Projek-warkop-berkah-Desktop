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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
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
    private JLabel identityLabel;
    private JLabel dateLabel;
    private JLabel brandFirstLabel;
    private JLabel brandSecondLabel;
    private JLabel sidebarFooter;
    private String fullApiStatus = "Memeriksa API…";
    private boolean apiConnected;
    private boolean compactSidebar;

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
        int sidebarWidth = sidebarWidthFor(width);
        compactSidebar = width < 900;
        sidebar.setBorder(BorderFactory.createEmptyBorder(26, compactSidebar ? 8 : 18, 20,
                compactSidebar ? 8 : 18));
        sidebar.setPreferredSize(new Dimension(sidebarWidth, 0));
        brandFirstLabel.setText(compactSidebar ? "WKB" : "WARUNG KOPI");
        brandSecondLabel.setVisible(!compactSidebar);
        sidebarFooter.setText(compactSidebar ? "WKB" : "Warung Kopi Berkah");
        navigationButtons.forEach((name, button) -> {
            button.setText(compactSidebar ? "" : navigationLabel(name, width));
            button.setHorizontalAlignment(compactSidebar ? SwingConstants.CENTER : SwingConstants.LEFT);
            button.setIconTextGap(compactSidebar ? 0 : 10);
            button.getAccessibleContext().setAccessibleName(name);
            button.setToolTipText(name);
        });
        apiStatus.setText(compactSidebar ? (apiConnected ? "API UP" : "API OFF") : fullApiStatus);
        int inset = width < 1000 ? 12 : width < 1350 ? 18 : 26;
        contentWrapper.setBorder(BorderFactory.createEmptyBorder(inset, inset, inset, inset));
        sidebar.revalidate();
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
        if (frameWidth < 1200) return 188;
        if (frameWidth < 1450) return 210;
        return 232;
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(210, 0));
        sidebar.setBackground(NAVY);
        sidebar.setBorder(BorderFactory.createEmptyBorder(24, 14, 18, 14));

        JPanel brand = new JPanel(new BorderLayout());
        brand.setOpaque(false);
        brandFirstLabel = new JLabel("WARUNG KOPI", SwingConstants.LEFT);
        brandFirstLabel.setForeground(Color.WHITE);
        brandFirstLabel.setFont(new Font("Segoe UI", Font.BOLD, 15));
        brandSecondLabel = new JLabel("BERKAH", SwingConstants.LEFT);
        brandSecondLabel.setForeground(UiTheme.ACCENT);
        brandSecondLabel.setFont(new Font("Segoe UI", Font.BOLD, 17));
        brand.setBorder(BorderFactory.createEmptyBorder(0, 0, 18, 0));
        brand.add(brandFirstLabel, BorderLayout.NORTH);
        brand.add(brandSecondLabel, BorderLayout.CENTER);
        JPanel menu = new JPanel(new GridLayout(0, 1, 0, 10));
        menu.setOpaque(false);
        for (String item : RoleAccess.visibleSections(apiClient.sessionManager())) {
            JButton button = new JButton(navigationLabel(item, 1200));
            button.setHorizontalAlignment(SwingConstants.LEFT);
            button.setIcon(CoffeeIcons.section(item, new Color(0xF8F4EC)));
            button.setIconTextGap(10);
            button.setToolTipText(item);
            button.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            button.setRolloverEnabled(true);
            UiTheme.styleNavigationButton(button);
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
        sidebarFooter = new JLabel("Warung Kopi Berkah", SwingConstants.LEFT);
        sidebarFooter.setForeground(new Color(0xD3DCCF));
        sidebarFooter.setFont(new Font("Segoe UI", Font.PLAIN, 12));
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
        JPanel footerInfo = new JPanel(new GridLayout(0, 1, 0, 4));
        footerInfo.setOpaque(false);
        footerInfo.add(sidebarFooter);
        footerInfo.add(apiStatus);
        footerPanel.add(footerInfo, BorderLayout.NORTH);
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
        wrapper.add(buildIdentityHeader(), BorderLayout.NORTH);
        wrapper.add(contentCards, BorderLayout.CENTER);
        selectNavigation(RoleAccess.DASHBOARD);
        activateAutoRefresh(RoleAccess.DASHBOARD);
        return wrapper;
    }

    private JPanel buildIdentityHeader() {
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBackground(UiTheme.CARD);
        header.setBorder(BorderFactory.createCompoundBorder(UiTheme.cardBorder(),
                BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        JLabel brand = new JLabel("Warung Kopi Berkah");
        brand.setFont(new Font("Segoe UI", Font.BOLD, 17));
        brand.setForeground(UiTheme.PRIMARY);
        JPanel identity = new JPanel(new java.awt.GridLayout(0, 1, 0, 2));
        identity.setOpaque(false);
        String name = apiClient.sessionManager().namaPegawai();
        String role = apiClient.sessionManager().peran();
        identityLabel = new JLabel((name == null || name.isBlank() ? "Pengguna" : name)
                + "  •  " + (role == null || role.isBlank() ? "Sesi aktif"
                        : role.toUpperCase(java.util.Locale.forLanguageTag("id-ID"))));
        identityLabel.setForeground(UiTheme.TEXT);
        identityLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        dateLabel = new JLabel(LocalDate.now(java.time.ZoneId.of("Asia/Jakarta"))
                .format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy",
                java.util.Locale.forLanguageTag("id-ID"))));
        dateLabel.setForeground(UiTheme.MUTED);
        dateLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        identity.add(identityLabel);
        identity.add(dateLabel);
        header.add(brand, BorderLayout.WEST);
        header.add(identity, BorderLayout.EAST);
        return header;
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
                apiConnected = true;
                fullApiStatus = "API Terhubung • HTTP 200";
                apiStatus.setText(compactSidebar ? "API UP" : fullApiStatus);
                apiStatus.setForeground(new Color(0xA8D5B5));
            } else if (status.statusCode() >= 0) {
                apiConnected = false;
                fullApiStatus = "API Tidak Terhubung • HTTP " + status.statusCode();
                apiStatus.setText(compactSidebar ? "API OFF" : fullApiStatus);
                apiStatus.setForeground(new Color(0xF0A097));
            } else {
                apiConnected = false;
                fullApiStatus = "API Tidak Terhubung";
                apiStatus.setText(compactSidebar ? "API OFF" : fullApiStatus);
                apiStatus.setForeground(new Color(0xF0A097));
            }
        }));
    }

    private record PageRefresh(int intervalMillis, BooleanSupplier allowed,
            Supplier<? extends CompletionStage<?>> refresh) { }
}
