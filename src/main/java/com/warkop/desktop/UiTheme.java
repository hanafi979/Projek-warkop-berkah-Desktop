package com.warkop.desktop;

import java.awt.Color;
import java.awt.Component;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FlowLayout;
import java.awt.GraphicsConfiguration;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager2;
import java.awt.RenderingHints;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.ButtonModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.Scrollable;
import javax.swing.border.Border;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.table.DefaultTableCellRenderer;

public final class UiTheme {

    // Coffee Modern tokens adapted from the approved handoff design.
    public static final Color PRIMARY = new Color(0x2F4A3A);
    public static final Color PRIMARY_HOVER = new Color(0x253C2F);
    public static final Color BACKGROUND = new Color(0xF7F2EA);
    public static final Color CARD = new Color(0xFFFDF9);
    public static final Color SURFACE_RAISED = new Color(0xF2EBE0);
    public static final Color SURFACE_MUTED = new Color(0xEDE4D6);
    public static final Color COFFEE = new Color(0xB4762A);
    public static final Color ACCENT = new Color(0xE8A33C);
    public static final Color ACCENT_SOFT = new Color(0xFBEBD1);
    public static final Color PRIMARY_SOFT = new Color(0xE2EAE1);
    public static final Color TEXT = new Color(0x2B231C);
    public static final Color MUTED = new Color(0x6E6156);
    public static final Color BORDER = new Color(0xE3D9CA);
    public static final Color BORDER_STRONG = new Color(0xCBBCA7);
    public static final Color SUCCESS = new Color(0x2F6B4F);
    public static final Color SUCCESS_SOFT = new Color(0xDFEFE3);
    public static final Color DANGER = new Color(0xA63A2E);
    public static final Color DANGER_SOFT = new Color(0xF8E1DC);
    public static final Color TABLE_HEADER = SURFACE_RAISED;
    private static final Font BODY = new Font("Segoe UI", Font.PLAIN, 14);
    private static final Font BUTTON = new Font("Segoe UI", Font.BOLD, 13);
    private static final Color NAVIGATION_TEXT = new Color(0xF8F4EC);
    private static final Color NAVIGATION_ACTIVE = BACKGROUND;
    private static final Color DETAIL_DISABLED_BACKGROUND = SURFACE_MUTED;
    private static final Color DETAIL_DISABLED_TEXT = MUTED;
    private static final Font PAGE_TITLE = new Font("Segoe UI", Font.BOLD, 27);
    private static final Font PAGE_SUBTITLE = new Font("Segoe UI", Font.PLAIN, 14);
    private static final Font SECTION_TITLE = new Font("Segoe UI", Font.BOLD, 16);
    private static final Font FEEDBACK = new Font("Segoe UI", Font.PLAIN, 12);
    private static final Color ROW_ALT = new Color(0xF8F5EF);

    private UiTheme() {
    }

    public static void install() {
        UIManager.put("Button.font", BUTTON);
        // Swing-created JOptionPane buttons inherit these defaults directly.
        // Keep their text dark on a light surface in every interaction state;
        // themed application buttons set their own colors in button().
        UIManager.put("Button.foreground", TEXT);
        UIManager.put("Button.background", ACCENT_SOFT);
        UIManager.put("Button.disabledText", TEXT);
        UIManager.put("Button.disabledBackground", ACCENT_SOFT);
        UIManager.put("Button.select", NAVIGATION_ACTIVE);
        UIManager.put("Button.rollover", Boolean.TRUE);
        UIManager.put("Button.rolloverBackground", NAVIGATION_ACTIVE);
        UIManager.put("Button.focus", COFFEE);
        UIManager.put("Button.highlight", CARD);
        UIManager.put("Button.shadow", BORDER);
        UIManager.put("Button.darkShadow", PRIMARY);
        UIManager.put("Label.font", BODY);
        UIManager.put("Label.foreground", TEXT);
        UIManager.put("TextField.font", BODY);
        UIManager.put("TextField.foreground", TEXT);
        UIManager.put("TextField.background", CARD);
        UIManager.put("TextField.caretForeground", PRIMARY);
        UIManager.put("TextField.selectionBackground", ACCENT_SOFT);
        UIManager.put("TextArea.font", BODY);
        UIManager.put("TextArea.foreground", TEXT);
        UIManager.put("TextArea.background", CARD);
        UIManager.put("ComboBox.font", BODY);
        UIManager.put("ComboBox.foreground", TEXT);
        UIManager.put("ComboBox.background", CARD);
        UIManager.put("Spinner.font", BODY);
        UIManager.put("Spinner.foreground", TEXT);
        UIManager.put("Spinner.background", CARD);
        UIManager.put("Table.font", BODY);
        UIManager.put("Table.foreground", TEXT);
        UIManager.put("Table.background", CARD);
        UIManager.put("Table.selectionBackground", ACCENT_SOFT);
        UIManager.put("Table.selectionForeground", TEXT);
        UIManager.put("TableHeader.font", new Font("Segoe UI", Font.BOLD, 12));
        UIManager.put("TableHeader.background", TABLE_HEADER);
        UIManager.put("TableHeader.foreground", TEXT);
        UIManager.put("Panel.background", BACKGROUND);
        UIManager.put("OptionPane.background", BACKGROUND);
        UIManager.put("OptionPane.messageForeground", TEXT);
        UIManager.put("OptionPane.buttonFont", BUTTON);
        UIManager.put("OptionPane.buttonBackground", ACCENT_SOFT);
        UIManager.put("OptionPane.buttonForeground", TEXT);
        UIManager.put("OptionPane.background", BACKGROUND);
        UIManager.put("OptionPane.messageForeground", TEXT);
        UIManager.put("OptionPane.foreground", TEXT);
        UIManager.put("OptionPane.messageFont", BODY);
        UIManager.put("OptionPane.border", BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        UIManager.put("ToolTip.background", PRIMARY);
        UIManager.put("ToolTip.foreground", CARD);
        UIManager.put("ToolTip.font", new Font("Segoe UI", Font.PLAIN, 12));
    }

    public static Font pageTitleFont() { return PAGE_TITLE; }
    public static Font pageSubtitleFont() { return PAGE_SUBTITLE; }
    public static Font sectionTitleFont() { return SECTION_TITLE; }
    public static Font feedbackFont() { return FEEDBACK; }

    public static void stylePageTitle(JLabel label) {
        label.setFont(PAGE_TITLE);
        label.setForeground(TEXT);
    }

    public static void stylePageSubtitle(JLabel label) {
        label.setFont(PAGE_SUBTITLE);
        label.setForeground(MUTED);
    }

    public static void styleSectionTitle(JLabel label) {
        label.setFont(SECTION_TITLE);
        label.setForeground(TEXT);
    }

    public static void styleFeedback(JLabel label) {
        label.setFont(FEEDBACK);
        label.setForeground(MUTED);
    }

    public static LayoutManager2 responsiveGrid(int minimumItemWidth, int horizontalGap,
            int verticalGap, int maximumColumns) {
        return new ResponsiveGridLayout(minimumItemWidth, horizontalGap, verticalGap, maximumColumns);
    }

    /** Flow layout that wraps controls while reporting a preferred size based on the available width. */
    public static FlowLayout wrappingFlow(int alignment, int horizontalGap, int verticalGap) {
        return new WrappingFlowLayout(alignment, horizontalGap, verticalGap);
    }

    public static void styleDialog(JDialog dialog) {
        dialog.getContentPane().setBackground(BACKGROUND);
        dialog.getRootPane().setBorder(BorderFactory.createLineBorder(BORDER));
    }

    /** Panel for scrollable content that fills the viewport width and scrolls vertically. */
    public static JPanel responsiveScrollablePanel(java.awt.LayoutManager layout) {
        return new ResponsiveScrollablePanel(layout);
    }

    /** Pack and clamp a dialog to the usable screen containing its owner/component. */
    public static void fitDialogToScreen(JDialog dialog, Component relativeTo) {
        dialog.pack();
        GraphicsConfiguration configuration = relativeTo == null ? null : relativeTo.getGraphicsConfiguration();
        if (configuration == null) configuration = GraphicsConfigurationHolder.defaultConfiguration();
        Rectangle bounds = configuration.getBounds();
        Insets screenInsets = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        int maxWidth = Math.max(320, bounds.width - screenInsets.left - screenInsets.right - 24);
        int maxHeight = Math.max(260, bounds.height - screenInsets.top - screenInsets.bottom - 24);
        if (dialog.getContentPane().getLayout() instanceof java.awt.BorderLayout layout) {
            Component center = layout.getLayoutComponent(java.awt.BorderLayout.CENTER);
            if (center != null && !(center instanceof JScrollPane)
                    && (center.getPreferredSize().height > maxHeight - 150
                        || center.getPreferredSize().width > maxWidth - 32)) {
                dialog.getContentPane().remove(center);
                JScrollPane scroll = new JScrollPane(center);
                scroll.setBorder(BorderFactory.createEmptyBorder());
                scroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
                scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
                scroll.getVerticalScrollBar().setUnitIncrement(18);
                scroll.setPreferredSize(new Dimension(Math.min(maxWidth - 32,
                        Math.max(280, center.getPreferredSize().width)),
                        Math.max(150, maxHeight - 150)));
                dialog.getContentPane().add(scroll, java.awt.BorderLayout.CENTER);
                dialog.pack();
            }
        }
        int width = Math.min(dialog.getWidth(), maxWidth);
        int height = Math.min(dialog.getHeight(), maxHeight);
        dialog.setMinimumSize(new Dimension(Math.min(360, maxWidth), Math.min(280, maxHeight)));
        dialog.setSize(width, height);
        dialog.setLocationRelativeTo(relativeTo);
        int x = Math.max(bounds.x + screenInsets.left + 12,
                Math.min(dialog.getX(), bounds.x + bounds.width - screenInsets.right - width - 12));
        int y = Math.max(bounds.y + screenInsets.top + 12,
                Math.min(dialog.getY(), bounds.y + bounds.height - screenInsets.bottom - height - 12));
        dialog.setLocation(x, y);
    }

    private static final class GraphicsConfigurationHolder {
        private static GraphicsConfiguration defaultConfiguration() {
            return java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getDefaultScreenDevice().getDefaultConfiguration();
        }
    }

    public static Border cardBorder() {
        return new RoundedCardBorder(16, 16, 18, 14, 18);
    }

    public static Border innerCardBorder() {
        return new RoundedCardBorder(13, 12, 14, 12, 14);
    }

    public static JButton button(String text, Color background, Color foreground) {
        JButton button = new JButton(text);
        // Avoid native Look-and-Feel button delegates overriding the explicit
        // Coffee Modern colors on some Windows themes.
        button.setUI(new BasicButtonUI());
        Color readableForeground = readableForeground(background);
        button.setFont(BUTTON);
        button.setForeground(readableForeground);
        button.setBackground(background);
        button.setFocusPainted(false);
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.putClientProperty("coffee.baseBackground", background);
        button.setBorder(buttonBorder(background, false, false));
        button.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent event) {
                button.putClientProperty("coffee.hovered", Boolean.TRUE);
                updateButtonState(button);
            }
            @Override public void mouseExited(MouseEvent event) {
                button.putClientProperty("coffee.hovered", Boolean.FALSE);
                updateButtonState(button);
            }
        });
        button.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) { updateButtonState(button); }
            @Override public void focusLost(FocusEvent event) { updateButtonState(button); }
        });
        button.getModel().addChangeListener(event -> updateButtonState(button));
        button.addPropertyChangeListener("enabled", event -> updateButtonState(button));
        return button;
    }

    public static void styleNavigationButton(JButton button) {
        // Use the same deterministic delegate as the other themed controls.
        // Windows' native button delegate can ignore custom foreground and
        // background colors, which made the light navigation text disappear
        // against a white button surface in the portable app-image.
        button.setUI(new BasicButtonUI());
        button.putClientProperty("coffee.navigation", Boolean.TRUE);
        button.putClientProperty("coffee.baseBackground", PRIMARY);
        button.putClientProperty("coffee.hovered", Boolean.FALSE);
        button.setForeground(NAVIGATION_TEXT);
        button.setBackground(PRIMARY);
        button.setFont(BUTTON);
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.setFocusPainted(false);
        button.setBorder(buttonBorder(PRIMARY, false, true));
        button.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent event) {
                button.putClientProperty("coffee.hovered", Boolean.TRUE);
                updateButtonState(button);
            }
            @Override public void mouseExited(MouseEvent event) {
                button.putClientProperty("coffee.hovered", Boolean.FALSE);
                updateButtonState(button);
            }
        });
        button.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) { updateButtonState(button); }
            @Override public void focusLost(FocusEvent event) { updateButtonState(button); }
        });
        button.getModel().addChangeListener(event -> updateButtonState(button));
        button.addPropertyChangeListener("enabled", event -> updateButtonState(button));
    }

    public static void styleDetailActionButton(JButton button) {
        button.putClientProperty("coffee.detailAction", Boolean.TRUE);
        updateButtonState(button);
    }

    public static void setNavigationActive(JButton button, boolean active) {
        button.putClientProperty("coffee.active", active);
        updateButtonState(button);
    }

    private static void updateButtonState(JButton button) {
        Object bgValue = button.getClientProperty("coffee.baseBackground");
        if (!(bgValue instanceof Color baseBackground)) return;
        boolean active = Boolean.TRUE.equals(button.getClientProperty("coffee.active"));
        boolean hovered = Boolean.TRUE.equals(button.getClientProperty("coffee.hovered"));
        ButtonModel model = button.getModel();

        if (Boolean.TRUE.equals(button.getClientProperty("coffee.detailAction"))) {
            Color background;
            Color foreground;
            if (!button.isEnabled()) {
                background = DETAIL_DISABLED_BACKGROUND;
                foreground = DETAIL_DISABLED_TEXT;
            } else if (model.isPressed() && model.isArmed()) {
                background = COFFEE.darker();
                foreground = Color.WHITE;
            } else {
                background = hovered ? PRIMARY_HOVER : PRIMARY;
                foreground = Color.WHITE;
            }
            button.setBackground(background);
            button.setForeground(foreground);
            button.setBorder(buttonBorder(background, button.hasFocus(), false));
            return;
        }

        if (Boolean.TRUE.equals(button.getClientProperty("coffee.navigation"))) {
            Color background;
            Color foreground;
            if (!button.isEnabled()) {
                background = blend(PRIMARY, PRIMARY_HOVER, 0.45f);
                foreground = blend(NAVIGATION_TEXT, MUTED, 0.28f);
            } else if (model.isPressed() && model.isArmed()) {
                background = PRIMARY_HOVER;
                foreground = Color.WHITE;
            } else if (active) {
                background = NAVIGATION_ACTIVE;
                foreground = PRIMARY;
            } else if (hovered || button.hasFocus()) {
                background = PRIMARY_HOVER;
                foreground = Color.WHITE;
            } else {
                background = PRIMARY;
                foreground = NAVIGATION_TEXT;
            }
            button.setBackground(background);
            button.setForeground(foreground);
            Border navBorder = buttonBorder(background, button.hasFocus(), true);
            if (active && button.isEnabled()) {
                navBorder = BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 3, 0, 0, ACCENT), navBorder);
            }
            button.setBorder(navBorder);
            return;
        }

        Color background;
        Color foreground;
        if (!button.isEnabled()) {
            background = blend(baseBackground, BACKGROUND, 0.55f);
            foreground = TEXT;
        } else if (model.isPressed() && model.isArmed()) {
            background = baseBackground.darker();
            foreground = readableForeground(background);
        } else if (active) {
            background = ACCENT_SOFT;
            foreground = TEXT;
        } else if (hovered || button.hasFocus()) {
            background = baseBackground.equals(PRIMARY) ? PRIMARY_HOVER : blend(baseBackground, ACCENT_SOFT, 0.22f);
            foreground = readableForeground(background);
        } else {
            background = baseBackground;
            foreground = readableForeground(background);
        }
        button.setBackground(background);
        button.setForeground(foreground);
        button.setBorder(buttonBorder(background, button.hasFocus(), Boolean.TRUE.equals(button.getClientProperty("coffee.navigation"))));
    }

    private static Border buttonBorder(Color background, boolean focused, boolean navigation) {
        Color line = focused ? COFFEE : (background.equals(CARD) || background.equals(ACCENT_SOFT) ? BORDER : background);
        int vertical = navigation ? (focused ? 11 : 12) : (focused ? 8 : 9);
        int left = navigation ? (focused ? 13 : 14) : (focused ? 11 : 12);
        int right = navigation ? (focused ? 9 : 10) : (focused ? 11 : 12);
        return new RoundedControlBorder(line, focused ? 2 : 1, navigation ? 13 : 10,
                vertical, left, vertical, right);
    }

    private static Color readableForeground(Color background) {
        double luminance = 0.2126 * linear(background.getRed()) + 0.7152 * linear(background.getGreen())
                + 0.0722 * linear(background.getBlue());
        if (luminance > 0.17) return TEXT;
        return Color.WHITE;
    }

    private static double linear(int channel) {
        double value = channel / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    private static Color blend(Color first, Color second, float ratio) {
        float inverse = 1f - ratio;
        return new Color(Math.round(first.getRed() * inverse + second.getRed() * ratio),
                Math.round(first.getGreen() * inverse + second.getGreen() * ratio),
                Math.round(first.getBlue() * inverse + second.getBlue() * ratio));
    }

    public static void styleTable(JTable table) {
        table.setFont(BODY);
        table.setForeground(TEXT);
        table.setBackground(CARD);
        table.setGridColor(BORDER);
        table.setShowGrid(false);
        table.setIntercellSpacing(new java.awt.Dimension(0, 0));
        table.setRowHeight(40);
        table.setSelectionBackground(ACCENT_SOFT);
        table.setSelectionForeground(TEXT);
        table.setFillsViewportHeight(true);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        table.getTableHeader().setForeground(TEXT);
        table.getTableHeader().setBackground(TABLE_HEADER);
        table.getTableHeader().setPreferredSize(new java.awt.Dimension(0, 40));
        table.getTableHeader().setReorderingAllowed(false);
        DefaultTableCellRenderer header = new DefaultTableCellRenderer();
        header.setFont(new Font("Segoe UI", Font.BOLD, 12));
        header.setForeground(TEXT);
        header.setBackground(TABLE_HEADER);
        header.setHorizontalAlignment(JLabel.CENTER);
        header.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
        table.getTableHeader().setDefaultRenderer(header);
        for (int column = 0; column < table.getColumnCount(); column++) {
            String heading = table.getColumnName(column).toLowerCase(java.util.Locale.ROOT);
            DefaultTableCellRenderer cell = new DefaultTableCellRenderer() {
                @Override
                public Component getTableCellRendererComponent(JTable source, Object value, boolean selected,
                        boolean focused, int row, int viewColumn) {
                    super.getTableCellRendererComponent(source, value, selected, focused, row, viewColumn);
                    setForeground(selected ? source.getSelectionForeground() : TEXT);
                    setBackground(selected ? source.getSelectionBackground() : (row % 2 == 0 ? CARD : ROW_ALT));
                    setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
                    return this;
                }
            };
            cell.setHorizontalAlignment(JLabel.CENTER);
            table.getColumnModel().getColumn(column).setCellRenderer(cell);
            int preferred = preferredTableColumnWidth(heading);
            int minimum = minimumTableColumnWidth(heading);
            table.getColumnModel().getColumn(column).setPreferredWidth(preferred);
            table.getColumnModel().getColumn(column).setMinWidth(minimum);
        }
        table.setToolTipText("");
        table.addMouseMotionListener(new MouseMotionAdapter() {
            @Override public void mouseMoved(MouseEvent event) {
                int row = table.rowAtPoint(event.getPoint());
                int column = table.columnAtPoint(event.getPoint());
                Object value = row < 0 || column < 0 ? null : table.getValueAt(row, column);
                String text = value == null ? null : value.toString();
                table.setToolTipText(text != null && text.length() > 24 ? text : null);
            }
        });
    }

    private static int preferredTableColumnWidth(String heading) {
        if (heading.contains("nama pesanan")) return 240;
        if (heading.contains("deskripsi")) return 220;
        if (heading.contains("nama produk")) return 180;
        if (heading.contains("nama pegawai") || heading.contains("nama kasir")) return 170;
        if (heading.contains("tanggal") && heading.contains("waktu")) return 210;
        if (heading.contains("tanggal")) return 170;
        if (heading.contains("metode") || heading.contains("status") || heading.contains("peran")) return 140;
        if (heading.contains("harga") || heading.contains("total") || heading.contains("subtotal")
                || heading.contains("pendapatan")) return 140;
        if (heading.contains("jumlah transaksi") || heading.contains("jumlah pembayaran")) return 155;
        if (heading.startsWith("id")) return 90;
        if (heading.contains("jumlah") || heading.contains("kuantitas") || heading.contains("stok")) return 100;
        return 130;
    }

    private static int minimumTableColumnWidth(String heading) {
        if (heading.contains("nama pesanan")) return 125;
        if (heading.contains("deskripsi")) return 120;
        if (heading.contains("nama produk") || heading.contains("nama pegawai") || heading.contains("nama kasir")) return 100;
        if (heading.contains("tanggal")) return 115;
        if (heading.contains("metode") || heading.contains("status") || heading.contains("peran")) return 85;
        if (heading.startsWith("id")) return 58;
        return 70;
    }

    public static DefaultTableCellRenderer badgeRenderer() {
        return new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                    boolean focused, int row, int column) {
                super.getTableCellRendererComponent(table, value, selected, focused, row, column);
                String text = value == null ? "" : value.toString();
                setHorizontalAlignment(CENTER);
                setOpaque(true);
                if (selected) {
                    setBackground(table.getSelectionBackground());
                    setForeground(table.getSelectionForeground());
                } else if (text.equalsIgnoreCase("aktif") || text.equalsIgnoreCase("selesai")
                        || text.equalsIgnoreCase("admin")) {
                    setBackground(SUCCESS_SOFT);
                    setForeground(PRIMARY);
                } else if (text.equalsIgnoreCase("nonaktif") || text.equalsIgnoreCase("dibatalkan")) {
                    setBackground(DANGER_SOFT);
                    setForeground(DANGER);
                } else if (text.equalsIgnoreCase("kasir")) {
                    setBackground(ACCENT_SOFT);
                    setForeground(PRIMARY);
                } else {
                    setBackground(row % 2 == 0 ? CARD : ROW_ALT);
                    setForeground(TEXT);
                }
                setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
                return this;
            }
        };
    }

    public static void styleInput(JComponent component) {
        component.setFont(BODY);
        component.setForeground(TEXT);
        component.setBackground(CARD);
        component.setBorder(new RoundedControlBorder(BORDER, 1, 10, 7, 10, 7, 10));
        component.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) {
                component.setBorder(new RoundedControlBorder(COFFEE, 2, 10, 6, 9, 6, 9));
            }
            @Override public void focusLost(FocusEvent event) {
                component.setBorder(new RoundedControlBorder(BORDER, 1, 10, 7, 10, 7, 10));
            }
        });
    }

    public static Color success() { return SUCCESS; }
    public static Color danger() { return DANGER; }

    private static final class ResponsiveGridLayout implements LayoutManager2 {
        private final int minimumItemWidth;
        private final int horizontalGap;
        private final int verticalGap;
        private final int maximumColumns;

        private ResponsiveGridLayout(int minimumItemWidth, int horizontalGap, int verticalGap, int maximumColumns) {
            this.minimumItemWidth = minimumItemWidth;
            this.horizontalGap = horizontalGap;
            this.verticalGap = verticalGap;
            this.maximumColumns = maximumColumns;
        }

        @Override public void addLayoutComponent(Component component, Object constraints) { }
        @Override public void addLayoutComponent(String name, Component component) { }
        @Override public void removeLayoutComponent(Component component) { }
        @Override public float getLayoutAlignmentX(Container target) { return 0f; }
        @Override public float getLayoutAlignmentY(Container target) { return 0f; }
        @Override public void invalidateLayout(Container target) { }
        @Override public Dimension maximumLayoutSize(Container target) {
            return new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE);
        }

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            Insets insets = parent.getInsets();
            int width = parent.getWidth();
            if (width <= 0) width = minimumItemWidth * maximumColumns
                    + horizontalGap * Math.max(0, maximumColumns - 1) + insets.left + insets.right;
            int columns = columns(Math.max(0, width - insets.left - insets.right), parent.getComponentCount());
            int rows = rowCount(parent.getComponentCount(), columns);
            int height = rowsHeight(parent, columns) + Math.max(0, rows - 1) * verticalGap
                    + insets.top + insets.bottom;
            return new Dimension(width, height);
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            Insets insets = parent.getInsets();
            int rows = parent.getComponentCount();
            return new Dimension(minimumItemWidth + insets.left + insets.right,
                    rowsHeight(parent, 1) + Math.max(0, rows - 1) * verticalGap + insets.top + insets.bottom);
        }

        @Override
        public void layoutContainer(Container parent) {
            Insets insets = parent.getInsets();
            int width = Math.max(0, parent.getWidth() - insets.left - insets.right);
            int columns = columns(width, parent.getComponentCount());
            int rows = rowCount(parent.getComponentCount(), columns);
            int cellWidth = columns == 0 ? width : (width - horizontalGap * (columns - 1)) / columns;
            int y = insets.top;
            for (int row = 0; row < rows; row++) {
                int height = rowHeight(parent, row, columns);
                int first = row * columns;
                int last = Math.min(parent.getComponentCount(), first + columns);
                for (int index = first; index < last; index++) {
                    int column = index - first;
                    int x = insets.left + column * (cellWidth + horizontalGap);
                    int itemWidth = column == columns - 1
                            ? width - column * (cellWidth + horizontalGap) : cellWidth;
                    parent.getComponent(index).setBounds(x, y, itemWidth, height);
                }
                y += height + verticalGap;
            }
        }

        private int columns(int width, int itemCount) {
            for (int count = maximumColumns; count > 1; count--) {
                if (width >= minimumItemWidth * count + horizontalGap * (count - 1)) {
                    if (count > 2 && itemCount % count == 1) return count - 1;
                    return count;
                }
            }
            return 1;
        }

        private int rowCount(int count, int columns) {
            return count == 0 ? 0 : (count + columns - 1) / columns;
        }

        private int rowsHeight(Container parent, int columns) {
            int height = 0;
            int rows = rowCount(parent.getComponentCount(), columns);
            for (int row = 0; row < rows; row++) height += rowHeight(parent, row, columns);
            return height;
        }

        private int rowHeight(Container parent, int row, int columns) {
            int height = 0;
            int first = row * columns;
            int last = Math.min(parent.getComponentCount(), first + columns);
            for (int index = first; index < last; index++) {
                height = Math.max(height, parent.getComponent(index).getPreferredSize().height);
            }
            return height;
        }
    }

    private static final class ResponsiveScrollablePanel extends JPanel implements Scrollable {
        private ResponsiveScrollablePanel(java.awt.LayoutManager layout) { super(layout); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) { return 18; }
        @Override public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return Math.max(48, visibleRect.height - 36);
        }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    private static final class WrappingFlowLayout extends FlowLayout {
        private WrappingFlowLayout(int alignment, int horizontalGap, int verticalGap) {
            super(alignment, horizontalGap, verticalGap);
        }

        @Override public Dimension preferredLayoutSize(Container target) {
            return wrappedSize(target, false);
        }

        @Override public Dimension minimumLayoutSize(Container target) {
            Dimension size = wrappedSize(target, true);
            size.width -= getHgap() + 1;
            return size;
        }

        private Dimension wrappedSize(Container target, boolean minimum) {
            synchronized (target.getTreeLock()) {
                Insets insets = target.getInsets();
                int available = target.getWidth();
                if (available <= 0 && target.getParent() != null) available = target.getParent().getWidth();
                if (available <= 0) available = Integer.MAX_VALUE / 4;
                available -= insets.left + insets.right + getHgap() * 2;
                int rowWidth = 0;
                int rowHeight = 0;
                int totalHeight = 0;
                int maxWidth = 0;
                int visible = 0;
                for (Component component : target.getComponents()) {
                    if (!component.isVisible()) continue;
                    Dimension preferred = minimum ? component.getMinimumSize() : component.getPreferredSize();
                    int next = rowWidth == 0 ? preferred.width : rowWidth + getHgap() + preferred.width;
                    if (rowWidth > 0 && next > available) {
                        maxWidth = Math.max(maxWidth, rowWidth);
                        totalHeight += rowHeight + getVgap();
                        rowWidth = preferred.width;
                        rowHeight = preferred.height;
                    } else {
                        rowWidth = next;
                        rowHeight = Math.max(rowHeight, preferred.height);
                    }
                    visible++;
                }
                if (visible > 0) {
                    maxWidth = Math.max(maxWidth, rowWidth);
                    totalHeight += rowHeight;
                }
                return new Dimension(maxWidth + insets.left + insets.right + getHgap() * 2,
                        totalHeight + insets.top + insets.bottom + getVgap() * 2);
            }
        }
    }

    private static final class RoundedCardBorder implements Border {
        private final int arc;
        private final Insets insets;

        RoundedCardBorder(int arc, int top, int left, int bottom, int right) {
            this.arc = arc;
            this.insets = new Insets(top, left, bottom, right);
        }

        @Override public Insets getBorderInsets(Component component) { return (Insets) insets.clone(); }
        @Override public boolean isBorderOpaque() { return false; }

        @Override public void paintBorder(Component component, Graphics graphics, int x, int y, int width, int height) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(BORDER);
            g2.drawRoundRect(x, y, width - 1, height - 1, arc, arc);
            g2.dispose();
        }
    }

    private static final class RoundedControlBorder implements Border {
        private final Color color;
        private final int stroke;
        private final int arc;
        private final Insets insets;

        private RoundedControlBorder(Color color, int stroke, int arc,
                int top, int left, int bottom, int right) {
            this.color = color;
            this.stroke = stroke;
            this.arc = arc;
            this.insets = new Insets(top, left, bottom, right);
        }

        @Override public Insets getBorderInsets(Component component) {
            return (Insets) insets.clone();
        }

        @Override public boolean isBorderOpaque() { return false; }

        @Override public void paintBorder(Component component, Graphics graphics,
                int x, int y, int width, int height) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.setStroke(new java.awt.BasicStroke(stroke));
                float inset = stroke / 2f;
                g.draw(new java.awt.geom.RoundRectangle2D.Float(x + inset, y + inset,
                        Math.max(0, width - stroke), Math.max(0, height - stroke), arc, arc));
            } finally {
                g.dispose();
            }
        }
    }
}
