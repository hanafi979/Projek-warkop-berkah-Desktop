package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public class KategoriPanel extends JPanel {

    private static final Color TEXT = UiTheme.TEXT;
    private static final Color MUTED = UiTheme.MUTED;
    private final ApiClient apiClient;
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"ID Kategori", "Nama Kategori", "Deskripsi"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(tableModel);
    private final JLabel feedback = new JLabel(" ");
    private List<Map<String, Object>> kategoriRows = new ArrayList<>();
    private boolean loadingCategories;

    public KategoriPanel(ApiClient apiClient) {
        this.apiClient = apiClient;
        setLayout(new BorderLayout(0, 18));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        add(buildTableCard(), BorderLayout.CENTER);
        loadKategori();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(0, 16));
        header.setOpaque(false);
        JPanel titleGroup = new JPanel(new BorderLayout(0, 6));
        titleGroup.setOpaque(false);
        JLabel title = new JLabel("Kategori");
        UiTheme.stylePageTitle(title);
        JLabel subtitle = new JLabel("Kelola kategori untuk mengelompokkan produk warkop.");
        UiTheme.stylePageSubtitle(subtitle);
        titleGroup.add(title, BorderLayout.NORTH);
        titleGroup.add(subtitle, BorderLayout.CENTER);
        header.add(titleGroup, BorderLayout.NORTH);

        JPanel actions = new JPanel(UiTheme.wrappingFlow(FlowLayout.RIGHT, 8, 6));
        actions.setOpaque(false);
        JButton refresh = button("Refresh", Color.WHITE, TEXT);
        refresh.addActionListener(event -> loadKategori());
        if (canManageCategories()) {
            JButton add = button("Tambah Kategori", UiTheme.COFFEE, Color.WHITE);
            JButton edit = button("Edit Kategori", Color.WHITE, TEXT);
            JButton delete = button("Hapus Kategori", UiTheme.DANGER, Color.WHITE);
            add.addActionListener(event -> openForm(null));
            edit.addActionListener(event -> editSelected());
            delete.addActionListener(event -> deleteSelected());
            actions.add(add);
            actions.add(edit);
            actions.add(delete);
        }
        actions.add(refresh);
        header.add(actions, BorderLayout.SOUTH);
        return header;
    }

    private JPanel buildTableCard() {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setBackground(UiTheme.CARD);
        card.setBorder(UiTheme.cardBorder());
        UiTheme.styleTable(table);
        table.setAutoCreateRowSorter(true);
        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        card.add(scrollPane, BorderLayout.CENTER);
        UiTheme.styleFeedback(feedback);
        card.add(feedback, BorderLayout.SOUTH);
        return card;
    }

    private JButton button(String text, Color background, Color foreground) {
        return UiTheme.button(text, background, foreground);
    }

    private CompletableFuture<Void> loadKategori() {
        return loadKategori(false);
    }

    private CompletableFuture<Void> loadKategori(boolean automatic) {
        if (loadingCategories) return CompletableFuture.completedFuture(null);
        loadingCategories = true;
        Object selectedId = selectedCategoryId();
        setFeedback("Memuat kategori…", MUTED);
        CompletableFuture<Void> completion = new CompletableFuture<>();
        apiClient.getKategori().whenComplete((items, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                if (automatic) setFeedback("Gagal memuat kategori: " + errorMessage(error), UiTheme.DANGER);
                else showApiError("Gagal memuat kategori", error);
                completion.completeExceptionally(error);
            } else {
                kategoriRows = items;
                tableModel.setRowCount(0);
                int selectedRow = -1;
                for (int row = 0; row < items.size(); row++) {
                    Map<String, Object> item = items.get(row);
                    tableModel.addRow(new Object[]{item.get("idKategori"), item.get("namaKategori"), item.get("deskripsi")});
                    if (selectedId != null && selectedId.equals(item.get("idKategori"))) selectedRow = row;
                }
                if (selectedRow >= 0) {
                    int viewRow = table.convertRowIndexToView(selectedRow);
                    if (viewRow >= 0) table.setRowSelectionInterval(viewRow, viewRow);
                }
                setFeedback(items.size() + " kategori dimuat.", MUTED);
                completion.complete(null);
            }
            loadingCategories = false;
        }));
        return completion;
    }

    boolean canAutoRefresh() { return !loadingCategories; }

    CompletableFuture<?> refreshAutomatically() {
        return canAutoRefresh() ? loadKategori(true) : CompletableFuture.completedFuture(null);
    }

    private Object selectedCategoryId() {
        int selected = table.getSelectedRow();
        if (selected < 0) return null;
        int row = table.convertRowIndexToModel(selected);
        return row >= 0 && row < kategoriRows.size() ? kategoriRows.get(row).get("idKategori") : null;
    }

    private String errorMessage(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException)
                && cause.getCause() != null) cause = cause.getCause();
        return cause instanceof ApiClient.ApiException apiError
                ? "HTTP " + apiError.getStatusCode() + ": " + apiError.getMessage()
                : cause.getMessage() == null ? cause.toString() : cause.getMessage();
    }

    private void editSelected() {
        if (!requireCategoryManagement()) return;
        int selected = table.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Pilih kategori yang akan diedit.", "Kategori", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        openForm(kategoriRows.get(table.convertRowIndexToModel(selected)));
    }

    private void deleteSelected() {
        if (!requireCategoryManagement()) return;
        int selected = table.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Pilih kategori yang akan dihapus.", "Kategori", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Map<String, Object> kategori = kategoriRows.get(table.convertRowIndexToModel(selected));
        int confirm = JOptionPane.showConfirmDialog(this,
                "Hapus kategori ‘" + kategori.get("namaKategori") + "’? Jika masih digunakan produk, backend dapat menolak penghapusan.",
                "Konfirmasi hapus", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) return;
        setFeedback("Menghapus kategori…", MUTED);
        apiClient.hapusKategori(number(kategori.get("idKategori"))).whenComplete((ignored, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) showApiError("Gagal menghapus kategori", error);
            else {
                showSuccess("Kategori berhasil dihapus.");
                loadKategori();
            }
        }));
    }

    private void openForm(Map<String, Object> existing) {
        if (!requireCategoryManagement()) return;
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this),
                existing == null ? "Tambah Kategori" : "Edit Kategori", JDialog.ModalityType.APPLICATION_MODAL);
        UiTheme.styleDialog(dialog);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        JPanel form = new JPanel(new GridLayout(0, 1, 0, 7));
        form.setBorder(BorderFactory.createEmptyBorder(20, 20, 14, 20));
        JLabel nameLabel = new JLabel("Nama Kategori");
        nameLabel.setForeground(TEXT);
        JTextField name = new JTextField(existing == null ? "" : string(existing.get("namaKategori")), 28);
        UiTheme.styleInput(name);
        JLabel descriptionLabel = new JLabel("Deskripsi");
        descriptionLabel.setForeground(TEXT);
        JTextArea description = new JTextArea(existing == null ? "" : string(existing.get("deskripsi")), 4, 28);
        UiTheme.styleInput(description);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        JScrollPane descriptionScroll = new JScrollPane(description);
        descriptionScroll.setPreferredSize(new Dimension(330, 90));
        form.add(nameLabel);
        form.add(name);
        form.add(descriptionLabel);
        form.add(descriptionScroll);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton cancel = button("Batal", Color.WHITE, TEXT);
        JButton save = button("Simpan", UiTheme.PRIMARY, Color.WHITE);
        cancel.addActionListener(event -> dialog.dispose());
        save.addActionListener(event -> saveKategori(dialog, existing, name, description, save));
        actions.add(cancel);
        actions.add(save);
        JScrollPane formScroll = new JScrollPane(form);
        formScroll.setBorder(BorderFactory.createEmptyBorder());
        formScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        formScroll.getVerticalScrollBar().setUnitIncrement(18);
        dialog.add(formScroll, BorderLayout.CENTER);
        dialog.add(actions, BorderLayout.SOUTH);
        UiTheme.fitDialogToScreen(dialog, this);
        dialog.setVisible(true);
    }

    private void saveKategori(JDialog dialog, Map<String, Object> existing, JTextField name,
            JTextArea description, JButton save) {
        if (!requireCategoryManagement()) return;
        String categoryName = name.getText().trim();
        if (categoryName.isBlank()) {
            JOptionPane.showMessageDialog(dialog, "Nama kategori wajib diisi.", "Validasi", JOptionPane.WARNING_MESSAGE);
            return;
        }
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("namaKategori", categoryName);
        String descriptionText = description.getText().trim();
        request.put("deskripsi", descriptionText.isEmpty() ? null : descriptionText);
        save.setEnabled(false);
        apiClient.simpanKategori(existing == null ? null : number(existing.get("idKategori")), request)
                .whenComplete((saved, error) -> SwingUtilities.invokeLater(() -> {
                    save.setEnabled(true);
                    if (error != null) showApiError("Gagal menyimpan kategori", error);
                    else {
                        dialog.dispose();
                        showSuccess(existing == null ? "Kategori berhasil ditambahkan." : "Kategori berhasil diperbarui.");
                        loadKategori();
                    }
                }));
    }

    private void showSuccess(String message) {
        setFeedback(message, UiTheme.SUCCESS);
        JOptionPane.showMessageDialog(this, message, "Berhasil", JOptionPane.INFORMATION_MESSAGE);
    }

    private void showApiError(String title, Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException) && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause instanceof ApiClient.ApiException apiError
                ? "HTTP " + apiError.getStatusCode() + ": " + apiError.getMessage()
                : cause.getMessage() == null ? cause.toString() : cause.getMessage();
        setFeedback(title + ": " + message, UiTheme.DANGER);
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.ERROR_MESSAGE);
    }

    private void setFeedback(String text, Color color) {
        feedback.setText(text);
        feedback.setForeground(color);
    }

    private String string(Object value) { return value == null ? "" : value.toString(); }
    private int number(Object value) { return value instanceof Number n ? n.intValue() : Integer.parseInt(value.toString()); }

    private boolean canManageCategories() {
        return RoleAccess.canManageCategories(apiClient.sessionManager());
    }

    private boolean requireCategoryManagement() {
        if (canManageCategories()) return true;
        RoleAccess.showDenied(this, "mengelola kategori");
        return false;
    }
}
