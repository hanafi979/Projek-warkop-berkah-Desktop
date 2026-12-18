package com.warkop.desktop;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public class SistemInformasiWarkopDesktop {

    private SistemInformasiWarkopDesktop() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // Tetap gunakan look and feel bawaan Swing jika sistem tidak tersedia.
            }
            UiTheme.install();
            ApiClient apiClient = new ApiClient();
            apiClient.restoreSession().whenComplete((restored, error) -> SwingUtilities.invokeLater(() -> {
                if (error == null && Boolean.TRUE.equals(restored)) {
                    new MainFrame(apiClient).setVisible(true);
                } else {
                    new LoginFrame(apiClient).setVisible(true);
                }
            }));
        });
    }
}
