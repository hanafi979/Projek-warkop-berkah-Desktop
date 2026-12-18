package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.GraphicsConfiguration;
import java.awt.Toolkit;
import java.util.concurrent.CompletionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

public final class LoginFrame extends JFrame {
    private final ApiClient apiClient;
    private final JTextField username = new JTextField(22);
    private final JPasswordField password = new JPasswordField(22);
    private final JButton loginButton = new JButton("Masuk");
    private final JLabel feedback = new JLabel(" ", SwingConstants.CENTER);

    public LoginFrame(ApiClient apiClient) {
        super("Masuk • Sistem Informasi Warkop");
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
        GraphicsConfiguration configuration = getGraphicsConfiguration();
        java.awt.Rectangle bounds = configuration.getBounds();
        Insets screenInsets = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        int availableWidth = Math.max(320, bounds.width - screenInsets.left - screenInsets.right - 24);
        int availableHeight = Math.max(280, bounds.height - screenInsets.top - screenInsets.bottom - 24);
        setMinimumSize(new Dimension(Math.min(360, availableWidth), Math.min(300, availableHeight)));
        setSize(Math.min(getWidth(), availableWidth), Math.min(getHeight(), availableHeight));
    }

    private JPanel buildContent() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiTheme.BACKGROUND);
        root.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(UiTheme.CARD);
        card.setBorder(BorderFactory.createCompoundBorder(UiTheme.cardBorder(),
                BorderFactory.createEmptyBorder(18, 20, 18, 20)));
        GridBagConstraints c = new GridBagConstraints();
        UiTheme.styleInput(username);
        UiTheme.styleInput(password);
        c.gridx = 0; c.gridy = 0; c.gridwidth = 2; c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 5, 0);
        JLabel heading = new JLabel("Selamat datang");
        heading.setFont(new Font("Segoe UI", Font.BOLD, 24));
        heading.setForeground(UiTheme.PRIMARY);
        card.add(heading, c);
        c.gridy++; c.insets = new Insets(0, 0, 22, 0);
        JLabel subtitle = new JLabel("Masuk untuk melanjutkan ke aplikasi Warkop");
        subtitle.setForeground(UiTheme.MUTED);
        card.add(subtitle, c);
        c.gridy++; c.gridwidth = 1; c.insets = new Insets(0, 0, 7, 12);
        card.add(new JLabel("Username"), c);
        c.gridx = 1; c.insets = new Insets(0, 0, 7, 0); c.fill = GridBagConstraints.HORIZONTAL;
        card.add(username, c);
        c.gridx = 0; c.gridy++; c.fill = GridBagConstraints.NONE; c.insets = new Insets(0, 0, 7, 12);
        card.add(new JLabel("Password"), c);
        c.gridx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.insets = new Insets(0, 0, 7, 0);
        card.add(password, c);
        c.gridx = 0; c.gridy++; c.gridwidth = 2; c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(8, 0, 8, 0);
        loginButton.setPreferredSize(new Dimension(0, 40));
        loginButton.setFont(new Font("Segoe UI", Font.BOLD, 13));
        loginButton.setFocusPainted(false);
        styleLoginButton();
        card.add(loginButton, c);
        c.gridy++; c.insets = new Insets(4, 0, 0, 0);
        feedback.setForeground(UiTheme.DANGER);
        card.add(feedback, c);
        root.add(card, BorderLayout.CENTER);
        return root;
    }

    private void styleLoginButton() {
        loginButton.setUI(new BasicButtonUI());
        loginButton.setForeground(Color.WHITE);
        loginButton.setBackground(UiTheme.PRIMARY);
        loginButton.setOpaque(true);
        loginButton.setContentAreaFilled(true);
        loginButton.setBorderPainted(true);
        loginButton.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.COFFEE),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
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
        } else if (loginButton.getModel().isRollover()) {
            background = UiTheme.PRIMARY_HOVER;
        } else {
            background = UiTheme.PRIMARY;
        }
        loginButton.setBackground(background);
        loginButton.setForeground(Color.WHITE);
    }

    private void login() {
        String user = username.getText().trim();
        char[] secret = password.getPassword();
        if (user.isBlank() || secret.length == 0) {
            java.util.Arrays.fill(secret, '\0');
            feedback.setText("Username dan password wajib diisi.");
            return;
        }
        loginButton.setEnabled(false);
        feedback.setForeground(UiTheme.MUTED);
        feedback.setText("Memeriksa akun…");
        apiClient.login(user, secret).whenComplete((identity, error) -> SwingUtilities.invokeLater(() -> {
            loginButton.setEnabled(true);
            if (error != null) {
                Throwable cause = error;
                while (cause instanceof CompletionException && cause.getCause() != null) cause = cause.getCause();
                feedback.setForeground(UiTheme.DANGER);
                feedback.setText(cause instanceof ApiClient.ApiException api
                        ? api.getMessage() : "Tidak dapat terhubung atau menyimpan sesi dengan aman.");
                password.setText("");
                return;
            }
            dispose();
            new MainFrame(apiClient).setVisible(true);
        }));
    }
}
