package com.warkop.desktop;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.net.ConnectException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Arrays;
import java.util.concurrent.CompletionException;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import javax.swing.plaf.basic.BasicButtonUI;

/** Coffee Modern sign-in screen. Login and session behavior remain API-backed. */
public final class LoginFrame extends JFrame {
    private static final int STACKED_BREAKPOINT = 760;
    private final ApiClient apiClient;
    private final JTextField username = new JTextField(22);
    private final JPasswordField password = new JPasswordField(22);
    private final JButton loginButton = new JButton("Masuk ke aplikasi");
    private final JLabel feedback = new JLabel(" ");
    private final JPanel feedbackCard = new JPanel(new BorderLayout(10, 0));

    public LoginFrame(ApiClient apiClient) {
        super("Masuk • Warung Kopi Berkah");
        this.apiClient = apiClient;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(true);
        setContentPane(buildContent());
        pack();
        fitLoginWindowToScreen();
        setLocationRelativeTo(null);
        loginButton.addActionListener(event -> login());
        getRootPane().setDefaultButton(loginButton);
    }

    private void fitLoginWindowToScreen() {
        java.awt.Rectangle bounds = getGraphicsConfiguration().getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(getGraphicsConfiguration());
        int availableWidth = Math.max(360, bounds.width - insets.left - insets.right - 20);
        int availableHeight = Math.max(300, bounds.height - insets.top - insets.bottom - 20);
        Dimension size = windowSizeFor(availableWidth, availableHeight);
        setMinimumSize(new Dimension(Math.min(440, availableWidth), Math.min(500, availableHeight)));
        setSize(size);
    }

    static Dimension windowSizeFor(int availableWidth, int availableHeight) {
        int width = Math.min(1080, Math.max(360, availableWidth));
        int height = Math.min(740, Math.max(300, availableHeight));
        return new Dimension(width, height);
    }

    static boolean usesStackedLayout(int width) {
        return width < STACKED_BREAKPOINT;
    }

    private JPanel buildContent() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiTheme.BACKGROUND);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        LoginCanvas canvas = new LoginCanvas();
        JScrollPane scroll = new JScrollPane(canvas);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        root.add(scroll, BorderLayout.CENTER);
        return root;
    }

    private final class LoginCanvas extends JPanel implements javax.swing.Scrollable {
        private final HeroPanel hero = new HeroPanel();
        private final FormPanel form = new FormPanel();

        private LoginCanvas() {
            setOpaque(false);
            setLayout(null);
            add(hero);
            add(form);
        }

        @Override public Dimension getPreferredSize() { return new Dimension(1020, 680); }
        @Override public Dimension getPreferredScrollableViewportSize() { return new Dimension(1020, 680); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
        @Override public int getScrollableUnitIncrement(java.awt.Rectangle visibleRect, int orientation, int direction) { return 20; }
        @Override public int getScrollableBlockIncrement(java.awt.Rectangle visibleRect, int orientation, int direction) { return Math.max(80, visibleRect.height - 40); }

        @Override public void doLayout() {
            int width = getWidth();
            int height = getHeight();
            if (usesStackedLayout(width)) {
                int inset = Math.min(10, Math.max(0, (width - 320) / 2));
                int cardWidth = Math.max(300, width - inset * 2);
                int heroHeight = 176;
                int gap = 12;
                int formHeight = Math.max(480, height - heroHeight - gap - 24);
                int combined = heroHeight + gap + formHeight;
                int y = Math.max(12, (height - combined) / 2);
                hero.setBounds(inset, y, cardWidth, heroHeight);
                form.setBounds(inset, y + heroHeight + gap, cardWidth, formHeight);
            } else {
                int cardWidth = Math.min(1080, width - 24);
                int cardHeight = Math.min(568, Math.max(500, height - 24));
                int x = Math.max(12, (width - cardWidth) / 2);
                int y = Math.max(12, (height - cardHeight) / 2);
                int heroWidth = Math.round(cardWidth * 0.405f);
                hero.setBounds(x, y, heroWidth, cardHeight);
                form.setBounds(x + heroWidth, y, cardWidth - heroWidth, cardHeight);
            }
        }
    }

    private static final class HeroPanel extends JPanel {
        private HeroPanel() {
            setOpaque(false);
            setLayout(new BorderLayout(0, 18));
            setBorder(BorderFactory.createEmptyBorder(30, 32, 26, 28));

            JPanel brand = new JPanel();
            brand.setOpaque(false);
            brand.setLayout(new BoxLayout(brand, BoxLayout.X_AXIS));
            JLabel mark = new JLabel(new CoffeeMarkIcon());
            mark.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 13));
            JPanel brandText = new JPanel();
            brandText.setOpaque(false);
            brandText.setLayout(new BoxLayout(brandText, BoxLayout.Y_AXIS));
            JLabel name = new JLabel("WARUNG KOPI");
            name.setFont(new Font("Segoe UI", Font.BOLD, 13));
            name.setForeground(new Color(0xF8F4EC));
            JLabel identity = new JLabel("BERKAH");
            identity.setFont(new Font("Segoe UI", Font.BOLD, 17));
            identity.setForeground(UiTheme.ACCENT);
            brandText.add(name);
            brandText.add(Box.createVerticalStrut(2));
            brandText.add(identity);
            brand.add(mark);
            brand.add(brandText);
            add(brand, BorderLayout.NORTH);

            JPanel message = new JPanel();
            message.setOpaque(false);
            message.setLayout(new BoxLayout(message, BoxLayout.Y_AXIS));
            JLabel eyebrow = new JLabel("LAYANAN HARIAN, LEBIH TERTATA");
            eyebrow.setFont(new Font("Segoe UI", Font.BOLD, 10));
            eyebrow.setForeground(new Color(0xE8A33C));
            JLabel headline = new JLabel("Selalu hangat.");
            headline.setFont(new Font("Segoe UI", Font.BOLD, 31));
            headline.setForeground(new Color(0xFFFDF9));
            JLabel headlineSecond = new JLabel("Selalu berkah.");
            headlineSecond.setFont(new Font("Segoe UI", Font.BOLD, 31));
            headlineSecond.setForeground(new Color(0xFFFDF9));
            JLabel description = new JLabel("Satu ruang untuk melayani pelanggan dan mengelola warkop.");
            description.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            description.setForeground(new Color(0xD8E0D8));
            description.setAlignmentX(LEFT_ALIGNMENT);
            description.setMaximumSize(new Dimension(330, 44));
            message.add(eyebrow);
            message.add(Box.createVerticalStrut(12));
            message.add(headline);
            message.add(headlineSecond);
            message.add(Box.createVerticalStrut(13));
            message.add(description);
            add(message, BorderLayout.CENTER);

            JLabel footer = new JLabel("SISTEM INFORMASI  ·  WARUNG KOPI BERKAH");
            footer.setFont(new Font("Segoe UI", Font.BOLD, 10));
            footer.setForeground(new Color(0xCFD8CF));
            add(footer, BorderLayout.SOUTH);
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(UiTheme.PRIMARY);
            g.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 26, 26));
            g.setColor(new Color(255, 255, 255, 14));
            g.fill(new Ellipse2D.Float(getWidth() - 190, getHeight() - 210, 250, 250));
            g.setColor(new Color(232, 163, 60, 36));
            g.setStroke(new BasicStroke(1.4f));
            g.draw(new Ellipse2D.Float(getWidth() - 158, getHeight() - 178, 186, 186));
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    private final class FormPanel extends JPanel {
        private FormPanel() {
            setOpaque(false);
            setBackground(UiTheme.CARD);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createCompoundBorder(UiTheme.cardBorder(),
                    BorderFactory.createEmptyBorder(34, 42, 30, 42)));

            JLabel section = new JLabel("AKSES AKUN");
            section.setFont(new Font("Segoe UI", Font.BOLD, 11));
            section.setForeground(UiTheme.COFFEE);
            section.setAlignmentX(LEFT_ALIGNMENT);
            JLabel heading = new JLabel("Selamat datang");
            heading.setFont(new Font("Segoe UI", Font.BOLD, 29));
            heading.setForeground(UiTheme.TEXT);
            heading.setAlignmentX(LEFT_ALIGNMENT);
            JLabel subtitle = new JLabel("Masuk untuk melanjutkan ke aplikasi.");
            subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            subtitle.setForeground(UiTheme.MUTED);
            subtitle.setAlignmentX(LEFT_ALIGNMENT);

            add(section);
            add(Box.createVerticalStrut(9));
            add(heading);
            add(Box.createVerticalStrut(5));
            add(subtitle);
            add(Box.createVerticalStrut(30));

            JLabel userLabel = fieldLabel("Username");
            username.setName("loginUsername");
            username.getAccessibleContext().setAccessibleName("Username");
            username.setToolTipText("Masukkan username akun Anda");
            UiTheme.styleInput(username);
            prepareField(username);
            add(userLabel);
            add(Box.createVerticalStrut(8));
            add(username);
            add(Box.createVerticalStrut(20));

            JLabel passwordLabel = fieldLabel("Password");
            password.setName("loginPassword");
            password.getAccessibleContext().setAccessibleName("Password");
            password.setToolTipText("Masukkan password akun Anda");
            UiTheme.styleInput(password);
            prepareField(password);
            add(passwordLabel);
            add(Box.createVerticalStrut(8));
            add(password);
            add(Box.createVerticalStrut(22));

            loginButton.setName("loginSubmit");
            loginButton.getAccessibleContext().setAccessibleName("Masuk ke aplikasi");
            loginButton.setPreferredSize(new Dimension(0, 48));
            loginButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
            loginButton.setFont(new Font("Segoe UI", Font.BOLD, 14));
            loginButton.setFocusPainted(false);
            loginButton.setAlignmentX(LEFT_ALIGNMENT);
            styleLoginButton();
            add(loginButton);
            add(Box.createVerticalStrut(18));

            feedbackCard.setOpaque(true);
            feedbackCard.setBackground(UiTheme.DANGER_SOFT);
            feedbackCard.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(UiTheme.DANGER_SOFT),
                    BorderFactory.createEmptyBorder(10, 12, 10, 12)));
            JLabel feedbackMark = new JLabel("!");
            feedbackMark.setFont(new Font("Segoe UI", Font.BOLD, 14));
            feedbackMark.setForeground(UiTheme.DANGER);
            feedbackMark.setPreferredSize(new Dimension(18, 20));
            feedback.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            feedback.setForeground(UiTheme.DANGER);
            feedbackCard.add(feedbackMark, BorderLayout.WEST);
            feedbackCard.add(feedback, BorderLayout.CENTER);
            feedbackCard.setAlignmentX(LEFT_ALIGNMENT);
            feedbackCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
            feedbackCard.setVisible(false);
            add(feedbackCard);

            add(Box.createVerticalGlue());
            JLabel helper = new JLabel("Gunakan akun yang terdaftar pada sistem.");
            helper.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            helper.setForeground(UiTheme.MUTED);
            helper.setAlignmentX(LEFT_ALIGNMENT);
            add(helper);
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(UiTheme.CARD);
            g.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 22, 22));
            g.dispose();
        }

        private void prepareField(JComponent component) {
            component.setFont(new Font("Segoe UI", Font.PLAIN, 15));
            component.setPreferredSize(new Dimension(280, 46));
            component.setMinimumSize(new Dimension(180, 46));
            component.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
            component.setAlignmentX(LEFT_ALIGNMENT);
        }

        private JLabel fieldLabel(String text) {
            JLabel label = new JLabel(text);
            label.setFont(new Font("Segoe UI", Font.BOLD, 13));
            label.setForeground(UiTheme.TEXT);
            label.setAlignmentX(LEFT_ALIGNMENT);
            return label;
        }
    }

    private static final class CoffeeMarkIcon implements Icon {
        @Override public int getIconWidth() { return 46; }
        @Override public int getIconHeight() { return 46; }

        @Override public void paintIcon(java.awt.Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.translate(x, y);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(UiTheme.ACCENT);
            g.fillRoundRect(0, 0, 46, 46, 14, 14);
            g.setColor(UiTheme.PRIMARY_HOVER);
            g.setStroke(new BasicStroke(2.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawRoundRect(12, 19, 20, 15, 3, 3);
            g.drawArc(29, 21, 9, 10, -80, 160);
            g.drawLine(15, 36, 34, 36);
            g.drawArc(16, 10, 6, 9, 35, 145);
            g.drawArc(25, 9, 6, 10, 35, 145);
            g.dispose();
        }
    }

    private void styleLoginButton() {
        loginButton.setUI(new BasicButtonUI());
        loginButton.setForeground(UiTheme.CARD);
        loginButton.setBackground(UiTheme.PRIMARY);
        loginButton.setOpaque(true);
        loginButton.setContentAreaFilled(true);
        loginButton.setBorderPainted(true);
        loginButton.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.PRIMARY),
                BorderFactory.createEmptyBorder(10, 16, 10, 16)));
        loginButton.setRolloverEnabled(true);
        loginButton.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent event) { updateLoginButtonState(); }
            @Override public void mouseExited(MouseEvent event) { updateLoginButtonState(); }
        });
        ChangeListener stateListener = event -> updateLoginButtonState();
        loginButton.getModel().addChangeListener(stateListener);
        loginButton.addPropertyChangeListener("enabled", event -> updateLoginButtonState());
        updateLoginButtonState();
    }

    private void updateLoginButtonState() {
        Color background;
        if (!loginButton.isEnabled()) {
            background = new Color(0x40594B);
        } else if (loginButton.getModel().isPressed() && loginButton.getModel().isArmed()) {
            background = UiTheme.PRIMARY.darker();
        } else if (loginButton.getModel().isRollover() || loginButton.hasFocus()) {
            background = UiTheme.PRIMARY_HOVER;
        } else {
            background = UiTheme.PRIMARY;
        }
        loginButton.setBackground(background);
        loginButton.setForeground(UiTheme.CARD);
    }

    private void showFeedback(String message, Color foreground) {
        feedback.setText(message);
        feedback.setForeground(foreground);
        feedbackCard.setVisible(message != null && !message.isBlank());
        FormPanel parent = (FormPanel) feedbackCard.getParent();
        if (parent != null) {
            parent.revalidate();
            parent.repaint();
        }
    }

    private void login() {
        String user = username.getText().trim();
        char[] secret = password.getPassword();
        if (user.isBlank() || secret.length == 0) {
            Arrays.fill(secret, '\0');
            showFeedback("Username dan password wajib diisi.", UiTheme.DANGER);
            return;
        }
        loginButton.setEnabled(false);
        showFeedback("Memeriksa akun…", UiTheme.MUTED);
        apiClient.login(user, secret).whenComplete((identity, error) -> SwingUtilities.invokeLater(() -> {
            loginButton.setEnabled(true);
            if (error != null) {
                showFeedback(friendlyLoginError(error), UiTheme.DANGER);
                password.setText("");
                return;
            }
            dispose();
            new MainFrame(apiClient).setVisible(true);
        }));
    }

    static String friendlyLoginError(Throwable failure) {
        Throwable current = failure;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        if (current instanceof ApiClient.ApiException api) {
            return api.getMessage();
        }
        for (Throwable cause = current; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConnectException || cause instanceof HttpConnectTimeoutException
                    || cause instanceof HttpTimeoutException) {
                return "API belum terhubung. Jalankan layanan melalui Launcher, lalu coba lagi.";
            }
        }
        return "Login belum selesai. Periksa koneksi API dan penyimpanan sesi, lalu coba lagi.";
    }
}
