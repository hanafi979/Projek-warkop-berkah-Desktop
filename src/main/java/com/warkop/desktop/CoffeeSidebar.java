package com.warkop.desktop;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.plaf.basic.BasicButtonUI;

/** Light, compact app navigation shell with role-filtered menus and pinned status footer. */
final class CoffeeSidebar extends JPanel {
    private static final Color SIDEBAR = UiTheme.CARD;
    private static final Color NAV_TEXT = UiTheme.TEXT;
    private static final Color STATUS_CARD = UiTheme.SURFACE_RAISED;
    private final Map<String, NavigationButton> navigation = new LinkedHashMap<>();
    private final JPanel brandLabels = new JPanel();
    private final JLabel businessName = new JLabel("Warung Kopi Berkah");
    private final JLabel statusHeading = new JLabel("Koneksi API");
    private final JLabel statusDot = new JLabel("●");
    private final JLabel apiStatus = new JLabel("Memeriksa API…");
    private final JButton logout = new JButton("Keluar");
    private boolean compact;
    private boolean narrow;
    private boolean connected;
    private String fullApiStatus = "Memeriksa API…";

    CoffeeSidebar(ApiClient apiClient, Consumer<String> onNavigate, Runnable onLogout) {
        super(new BorderLayout(0, 0));
        setName("coffee-sidebar");
        setOpaque(true);
        setBackground(SIDEBAR);
        setBorder(BorderFactory.createEmptyBorder(16, 12, 12, 12));
        add(buildBrand(), BorderLayout.NORTH);
        add(buildNavigation(apiClient, onNavigate), BorderLayout.CENTER);
        add(buildFooter(onLogout), BorderLayout.SOUTH);
        setPreferredSize(new Dimension(212, 0));
    }

    private JPanel buildBrand() {
        JPanel brand = new JPanel(new BorderLayout(9, 0));
        brand.setName("sidebar-brand");
        brand.setOpaque(false);
        brand.setBorder(BorderFactory.createEmptyBorder(0, 2, 18, 2));
        JLabel mark = new JLabel(new BrandMark());
        mark.setName("sidebar-brand-mark");
        brandLabels.setName("sidebar-brand-labels");
        brandLabels.setOpaque(false);
        brandLabels.setLayout(new BoxLayout(brandLabels, BoxLayout.Y_AXIS));
        JLabel first = new JLabel("WARUNG KOPI");
        first.setName("sidebar-brand-name");
        first.setForeground(UiTheme.PRIMARY);
        first.setFont(new Font("Segoe UI", Font.BOLD, 11));
        JLabel second = new JLabel("BERKAH");
        second.setName("sidebar-brand-accent");
        second.setForeground(UiTheme.COFFEE);
        second.setFont(new Font("Segoe UI", Font.BOLD, 13));
        first.setAlignmentX(LEFT_ALIGNMENT);
        second.setAlignmentX(LEFT_ALIGNMENT);
        brandLabels.add(first);
        brandLabels.add(second);
        brand.add(mark, BorderLayout.WEST);
        brand.add(brandLabels, BorderLayout.CENTER);
        return brand;
    }

    private JScrollPane buildNavigation(ApiClient apiClient, Consumer<String> onNavigate) {
        JPanel rows = new JPanel();
        rows.setName("sidebar-navigation");
        rows.setOpaque(false);
        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        rows.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        for (String section : RoleAccess.visibleSections(apiClient.sessionManager())) {
            NavigationButton button = new NavigationButton(MainFrame.navigationLabel(section, 1200));
            button.setName("nav-" + section);
            button.setIcon(CoffeeIcons.section(section, NAV_TEXT));
            button.setIconTextGap(9);
            button.setToolTipText(section);
            button.getAccessibleContext().setAccessibleName(section);
            button.setPreferredSize(new Dimension(0, 36));
            button.setMinimumSize(new Dimension(0, 36));
            button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
            button.setAlignmentX(LEFT_ALIGNMENT);
            button.addActionListener(event -> onNavigate.accept(section));
            navigation.put(section, button);
            rows.add(button);
            rows.add(Box.createVerticalStrut(5));
        }
        JScrollPane scroll = new JScrollPane(rows);
        scroll.setName("sidebar-navigation-scroll");
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        return scroll;
    }

    private JPanel buildFooter(Runnable onLogout) {
        JPanel footer = new JPanel(new BorderLayout(0, 9));
        footer.setName("sidebar-footer");
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));

        JPanel statusCard = new JPanel(new BorderLayout(6, 5));
        statusCard.setName("api-status-card");
        statusCard.setOpaque(true);
        statusCard.setBackground(STATUS_CARD);
        statusCard.setBorder(BorderFactory.createEmptyBorder(8, 9, 8, 9));
        businessName.setName("sidebar-business-name");
        businessName.setForeground(UiTheme.TEXT);
        businessName.setFont(new Font("Segoe UI", Font.BOLD, 11));
        JPanel statusHeadingRow = new JPanel(new BorderLayout(5, 0));
        statusHeadingRow.setOpaque(false);
        statusDot.setName("api-status-dot");
        statusDot.setForeground(UiTheme.MUTED);
        statusDot.setFont(new Font("Segoe UI", Font.BOLD, 10));
        statusHeading.setForeground(UiTheme.MUTED);
        statusHeading.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        statusHeadingRow.add(statusDot, BorderLayout.WEST);
        statusHeadingRow.add(statusHeading, BorderLayout.CENTER);
        apiStatus.setName("api-status-text");
        apiStatus.setForeground(UiTheme.MUTED);
        apiStatus.setFont(new Font("Segoe UI", Font.BOLD, 10));
        JPanel statusContent = new JPanel();
        statusContent.setOpaque(false);
        statusContent.setLayout(new BoxLayout(statusContent, BoxLayout.Y_AXIS));
        statusContent.add(businessName);
        statusContent.add(Box.createVerticalStrut(4));
        statusContent.add(statusHeadingRow);
        statusContent.add(Box.createVerticalStrut(2));
        statusContent.add(apiStatus);
        statusCard.add(statusContent, BorderLayout.CENTER);
        footer.add(statusCard, BorderLayout.NORTH);

        logout.setName("sidebar-logout");
        logout.setUI(new BasicButtonUI());
        logout.setHorizontalAlignment(SwingConstants.LEFT);
        logout.setForeground(UiTheme.PRIMARY);
        logout.setBackground(SIDEBAR);
        logout.setOpaque(false);
        logout.setContentAreaFilled(false);
        logout.setFocusPainted(false);
        logout.setFont(new Font("Segoe UI", Font.BOLD, 12));
        logout.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.ACCENT, 1, true),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        logout.setPreferredSize(new Dimension(0, 36));
        logout.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent event) { logout.setOpaque(true); logout.setBackground(STATUS_CARD); }
            @Override public void mouseExited(MouseEvent event) { logout.setOpaque(false); logout.repaint(); }
        });
        logout.addActionListener(event -> onLogout.run());
        footer.add(logout, BorderLayout.SOUTH);
        return footer;
    }

    void setActive(String section) {
        navigation.forEach((name, button) -> button.setActive(name.equals(section)));
    }

    void setApiStatus(String text, boolean isConnected) {
        fullApiStatus = text;
        connected = isConnected;
        apiStatus.setText(compact ? (connected ? "UP" : "OFF")
                : narrow ? (connected ? "HTTP 200" : "Tidak tersedia") : text);
        Color statusColor = connected ? UiTheme.SUCCESS : UiTheme.DANGER;
        apiStatus.setForeground(statusColor);
        statusDot.setForeground(statusColor);
    }

    void setLogoutBusy(boolean busy) {
        logout.setEnabled(!busy);
        logout.setText(busy ? "Keluar…" : "Keluar");
    }

    void adaptToWidth(int width, int sidebarWidth) {
        compact = width < 900;
        narrow = sidebarWidth < 180;
        setPreferredSize(new Dimension(sidebarWidth, 0));
        setBorder(BorderFactory.createEmptyBorder(14, compact ? 7 : 11, 10, compact ? 7 : 11));
        brandLabels.setVisible(!compact);
        businessName.setFont(new Font("Segoe UI", Font.BOLD, narrow ? 9 : 11));
        businessName.setVisible(!compact);
        statusHeading.setText(compact ? "API" : "Koneksi API");
        navigation.forEach((section, button) -> {
            button.setText(compact ? "" : MainFrame.navigationLabel(section, width));
            button.setHorizontalAlignment(compact ? SwingConstants.CENTER : SwingConstants.LEFT);
            button.setIconTextGap(compact ? 0 : 9);
            button.setToolTipText(section);
        });
        apiStatus.setVisible(true);
        if (compact) {
            apiStatus.setText(connected ? "UP" : "OFF");
            logout.setHorizontalAlignment(SwingConstants.CENTER);
        } else if (narrow) {
            apiStatus.setText(connected ? "HTTP 200" : "Tidak tersedia");
            logout.setHorizontalAlignment(SwingConstants.LEFT);
        } else {
            apiStatus.setText(fullApiStatus);
            logout.setHorizontalAlignment(SwingConstants.LEFT);
        }
        revalidate();
        repaint();
    }

    private static final class NavigationButton extends JButton {
        private boolean active;
        private boolean hovered;

        NavigationButton(String text) {
            super(text);
            setUI(new BasicButtonUI());
            setOpaque(false);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
            setFont(new Font("Segoe UI", Font.PLAIN, 12));
            setForeground(NAV_TEXT);
            setBackground(SIDEBAR);
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent event) { hovered = true; updateColors(); }
                @Override public void mouseExited(MouseEvent event) { hovered = false; updateColors(); }
            });
        }

        void setActive(boolean value) {
            active = value;
            updateColors();
        }

        private void updateColors() {
            Color background = active ? UiTheme.PRIMARY : hovered ? UiTheme.SURFACE_RAISED : SIDEBAR;
            Color foreground = active ? UiTheme.CARD : NAV_TEXT;
            setBackground(background);
            setForeground(foreground);
            setIcon(CoffeeIcons.section(getName(), foreground));
            repaint();
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (active) {
                g.setColor(UiTheme.PRIMARY);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            } else if (hovered) {
                g.setColor(UiTheme.SURFACE_RAISED);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            }
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    private static final class BrandMark extends JComponent implements Icon {
        BrandMark() { setPreferredSize(new Dimension(30, 30)); }
        @Override public int getIconWidth() { return 30; }
        @Override public int getIconHeight() { return 30; }
        @Override protected void paintComponent(Graphics graphics) { paintIcon(this, graphics, 0, 0); }
        @Override public void paintIcon(java.awt.Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.translate(x, y);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(UiTheme.ACCENT);
            g.fillRoundRect(0, 0, 30, 30, 8, 8);
            g.setColor(UiTheme.PRIMARY);
            g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawRoundRect(8, 11, 12, 9, 2, 2);
            g.drawArc(18, 13, 5, 5, -80, 160);
            g.drawLine(9, 9, 19, 9);
            g.drawArc(10, 5, 4, 5, 0, 180);
            g.dispose();
        }
    }
}
