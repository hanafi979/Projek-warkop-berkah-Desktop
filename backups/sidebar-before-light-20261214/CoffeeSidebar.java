package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;

/** Purpose-built app navigation shell: brand, role-filtered navigation, and pinned footer. */
final class CoffeeSidebar extends JPanel {
    private static final Color ON_DARK = new Color(0xF8F4EC);
    private static final Color FOOTER_TEXT = new Color(0xD6DED5);
    private final Map<String, JButton> navigation = new LinkedHashMap<>();
    private final JLabel businessName = new JLabel("Warung Kopi Berkah");
    private final JLabel apiStatus = new JLabel("Memeriksa API…");
    private final JButton logout = new JButton("Keluar");
    private boolean compact;

    CoffeeSidebar(ApiClient apiClient, Consumer<String> onNavigate, Runnable onLogout) {
        super(new BorderLayout(0, 0));
        setOpaque(true);
        setBackground(UiTheme.PRIMARY);
        setBorder(BorderFactory.createEmptyBorder(26, 16, 18, 16));
        add(buildBrand(), BorderLayout.NORTH);
        add(buildNavigation(apiClient, onNavigate), BorderLayout.CENTER);
        add(buildFooter(onLogout), BorderLayout.SOUTH);
        setPreferredSize(new Dimension(232, 0));
    }

    private JPanel buildBrand() {
        JPanel brand = new JPanel(new GridLayout(0, 1, 0, 3));
        brand.setOpaque(false);
        brand.setBorder(BorderFactory.createEmptyBorder(0, 4, 28, 0));
        JLabel first = new JLabel("WARUNG KOPI");
        first.setForeground(ON_DARK);
        first.setFont(new Font("Segoe UI", Font.BOLD, 14));
        JLabel second = new JLabel("BERKAH");
        second.setForeground(UiTheme.ACCENT);
        second.setFont(new Font("Segoe UI", Font.BOLD, 20));
        brand.add(first);
        brand.add(second);
        return brand;
    }

    private JScrollPane buildNavigation(ApiClient apiClient, Consumer<String> onNavigate) {
        JPanel rows = new JPanel(new GridLayout(0, 1, 0, 10));
        rows.setOpaque(false);
        rows.setBorder(BorderFactory.createEmptyBorder(2, 0, 14, 0));
        for (String section : RoleAccess.visibleSections(apiClient.sessionManager())) {
            JButton button = new JButton(MainFrame.navigationLabel(section, 1200));
            button.setName("nav-" + section);
            button.setHorizontalAlignment(SwingConstants.LEFT);
            button.setIcon(CoffeeIcons.section(section, ON_DARK));
            button.setIconTextGap(12);
            button.setToolTipText(section);
            button.getAccessibleContext().setAccessibleName(section);
            button.setPreferredSize(new Dimension(0, 44));
            UiTheme.styleNavigationButton(button);
            button.addActionListener(event -> onNavigate.accept(section));
            navigation.put(section, button);
            rows.add(button);
        }
        JScrollPane scroll = new JScrollPane(rows);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        return scroll;
    }

    private JPanel buildFooter(Runnable onLogout) {
        JPanel footer = new JPanel(new BorderLayout(0, 14));
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(255, 255, 255, 45)),
                BorderFactory.createEmptyBorder(16, 2, 0, 2)));
        JPanel info = new JPanel(new GridLayout(0, 1, 0, 6));
        info.setOpaque(false);
        businessName.setForeground(FOOTER_TEXT);
        businessName.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        apiStatus.setForeground(new Color(0xB9D9C2));
        apiStatus.setFont(new Font("Segoe UI", Font.BOLD, 12));
        info.add(businessName);
        info.add(apiStatus);
        footer.add(info, BorderLayout.NORTH);

        logout.setName("sidebar-logout");
        logout.setUI(new javax.swing.plaf.basic.BasicButtonUI());
        logout.setHorizontalAlignment(SwingConstants.LEFT);
        logout.setForeground(ON_DARK);
        logout.setBackground(UiTheme.PRIMARY);
        logout.setOpaque(true);
        logout.setContentAreaFilled(true);
        logout.setFocusPainted(false);
        logout.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.ACCENT, 1),
                BorderFactory.createEmptyBorder(9, 13, 9, 13)));
        logout.setPreferredSize(new Dimension(0, 42));
        logout.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent event) { logout.setBackground(UiTheme.PRIMARY_HOVER); }
            @Override public void mouseExited(MouseEvent event) { logout.setBackground(UiTheme.PRIMARY); }
        });
        logout.addActionListener(event -> onLogout.run());
        footer.add(logout, BorderLayout.SOUTH);
        return footer;
    }

    void setActive(String section) {
        navigation.forEach((name, button) -> {
            boolean active = name.equals(section);
            UiTheme.setNavigationActive(button, active);
            button.setIcon(CoffeeIcons.section(name, active ? UiTheme.PRIMARY : ON_DARK));
        });
    }

    void setApiStatus(String text, boolean connected) {
        apiStatus.setText(compact ? (connected ? "API UP" : "API OFF") : text);
        apiStatus.setForeground(connected ? new Color(0xB9D9C2) : new Color(0xF0A097));
    }

    void setLogoutBusy(boolean busy) {
        logout.setEnabled(!busy);
        logout.setText(busy ? "Keluar…" : "Keluar");
    }

    void adaptToWidth(int width, int sidebarWidth) {
        compact = width < 900;
        setPreferredSize(new Dimension(sidebarWidth, 0));
        setBorder(BorderFactory.createEmptyBorder(26, compact ? 8 : 16, 18, compact ? 8 : 16));
        navigation.forEach((section, button) -> {
            button.setText(compact ? "" : MainFrame.navigationLabel(section, width));
            button.setHorizontalAlignment(compact ? SwingConstants.CENTER : SwingConstants.LEFT);
            button.setIconTextGap(compact ? 0 : 12);
            button.setToolTipText(section);
        });
        businessName.setText(compact ? "WKB" : "Warung Kopi Berkah");
        revalidate();
    }
}
