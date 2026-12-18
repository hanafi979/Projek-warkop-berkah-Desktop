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
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public class PegawaiPanel extends JPanel {

    private static final Color TEXT = UiTheme.TEXT;
    private static final Color MUTED = UiTheme.MUTED;
    private final ApiClient apiClient;
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"ID Pegawai", "Nama Pegawai", "Username", "Peran", "Telepon", "Status Aktif"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(tableModel);
    private final JLabel feedback = new JLabel(" ");
    private List<Map<String, Object>> pegawaiRows = new ArrayList<>();
    private boolean loadingEmployees;

    public PegawaiPanel(ApiClient apiClient) {
        this.apiClient = apiClient;
        setLayout(new BorderLayout(0, 18));
        setOpaque(false);
        if (!RoleAccess.canAccessSection(apiClient.sessionManager(), RoleAccess.EMPLOYEES)) {
            throw new SecurityException("Role Anda tidak diizinkan membuka menu Pegawai.");
        }
        add(buildHeader(), BorderLayout.NORTH);
        add(buildTableCard(), BorderLayout.CENTER);
        loadPegawai();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(0, 16));
        header.setOpaque(false);
        JPanel titleGroup = new JPanel(new BorderLayout(0, 6));
        titleGroup.setOpaque(false);
        JLabel title = new JLabel("Pegawai");
        UiTheme.stylePageTitle(title);
        JLabel subtitle = new JLabel("Kelola akun, peran, dan status pegawai warkop.");
        UiTheme.stylePageSubtitle(subtitle);
        titleGroup.add(title, BorderLayout.NORTH);
        titleGroup.add(subtitle, BorderLayout.CENTER);
        header.add(titleGroup, BorderLayout.NORTH);

        JPanel actions = new JPanel(UiTheme.wrappingFlow(FlowLayout.RIGHT, 8, 6));
        actions.setOpaque(false);
        JButton add = button("Tambah Pegawai", UiTheme.COFFEE, Color.WHITE);
        JButton edit = button("Edit Pegawai", Color.WHITE, TEXT);
        JButton delete = button("Hapus Pegawai", UiTheme.DANGER, Color.WHITE);
        JButton refresh = button("Refresh", Color.WHITE, TEXT);
        add.addActionListener(event -> openForm(null));
        edit.addActionListener(event -> editSelected());
        delete.addActionListener(event -> deleteSelected());
        refresh.addActionListener(event -> loadPegawai());
        actions.add(add);
        actions.add(edit);
        actions.add(delete);
        actions.add(refresh);
        header.add(actions, BorderLayout.SOUTH);
        return header;
    }

    private JPanel buildTableCard() {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setBackground(UiTheme.CARD);
        card.setBorder(UiTheme.cardBorder());
        UiTheme.styleTable(table);
        table.getColumnModel().getColumn(3).setCellRenderer(UiTheme.badgeRenderer());
        table.getColumnModel().getColumn(5).setCellRenderer(UiTheme.badgeRenderer());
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

    private CompletableFuture<Void> loadPegawai() {
        return loadPegawai(false);
    }

    private CompletableFuture<Void> loadPegawai(boolean automatic) {
        if (loadingEmployees) return CompletableFuture.completedFuture(null);
        if (!requireEmployeeManagement()) return CompletableFuture.completedFuture(null);
        loadingEmployees = true;
        Object selectedId = selectedEmployeeId();
        setFeedback("Memuat pegawai…", MUTED);
        CompletableFuture<Void> completion = new CompletableFuture<>();
        apiClient.getPegawai().whenComplete((items, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                if (automatic) setFeedback("Gagal memuat pegawai: " + errorMessage(error), UiTheme.DANGER);
                else showApiError("Gagal memuat pegawai", error);
                completion.completeExceptionally(error);
            } else {
                pegawaiRows = items;
                tableModel.setRowCount(0);
                int selectedRow = -1;
                for (int row = 0; row < items.size(); row++) {
                    Map<String, Object> item = items.get(row);
                    String activeText = Boolean.TRUE.equals(item.get("aktif")) ? "Aktif"
                            : Boolean.FALSE.equals(item.get("aktif")) ? "Nonaktif" : "-";
                    tableModel.addRow(new Object[]{item.get("idPegawai"), item.get("namaPegawai"), item.get("username"),
                        item.get("peran"), item.get("telepon"), activeText});
                    if (selectedId != null && selectedId.equals(item.get("idPegawai"))) selectedRow = row;
                }
                if (selectedRow >= 0) {
                    int viewRow = table.convertRowIndexToView(selectedRow);
                    if (viewRow >= 0) table.setRowSelectionInterval(viewRow, viewRow);
                }
                setFeedback(items.size() + " pegawai dimuat.", MUTED);
                completion.complete(null);
            }
            loadingEmployees = false;
        }));
        return completion;
    }

    boolean canAutoRefresh() { return !loadingEmployees && RoleAccess.isAdmin(apiClient.sessionManager()); }

    CompletableFuture<?> refreshAutomatically() {
        return canAutoRefresh() ? loadPegawai(true) : CompletableFuture.completedFuture(null);
    }

    private Object selectedEmployeeId() {
        int selected = table.getSelectedRow();
        if (selected < 0) return null;
        int row = table.convertRowIndexToModel(selected);
        return row >= 0 && row < pegawaiRows.size() ? pegawaiRows.get(row).get("idPegawai") : null;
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
        if (!requireEmployeeManagement()) return;
        int selected = table.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Pilih pegawai yang akan diedit.", "Pegawai", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        openForm(pegawaiRows.get(table.convertRowIndexToModel(selected)));
    }

    private void deleteSelected() {
        if (!requireEmployeeManagement()) return;
        int selected = table.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Pilih pegawai yang akan dihapus.", "Pegawai", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Map<String, Object> pegawai = pegawaiRows.get(table.convertRowIndexToModel(selected));
        int confirm = JOptionPane.showConfirmDialog(this,
                "Hapus pegawai ‘" + pegawai.get("namaPegawai") + "’?", "Konfirmasi hapus",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) return;
        setFeedback("Menghapus pegawai…", MUTED);
        apiClient.hapusPegawai(number(pegawai.get("idPegawai"))).whenComplete((ignored, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) showApiError("Gagal menghapus pegawai", error);
            else {
                showSuccess("Pegawai berhasil dihapus.");
                loadPegawai();
            }
        }));
    }

    private void openForm(Map<String, Object> existing) {
        if (!requireEmployeeManagement()) return;
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this),
                existing == null ? "Tambah Pegawai" : "Edit Pegawai", JDialog.ModalityType.APPLICATION_MODAL);
        UiTheme.styleDialog(dialog);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        JPanel form = new JPanel(new GridLayout(0, 2, 12, 12));
        form.setBorder(BorderFactory.createEmptyBorder(20, 20, 14, 20));
        JTextField name = new JTextField(existing == null ? "" : string(existing.get("namaPegawai")), 22);
        UiTheme.styleInput(name);
        JTextField username = new JTextField(existing == null ? "" : string(existing.get("username")), 22);
        UiTheme.styleInput(username);
        JPasswordField password = new JPasswordField(22);
        UiTheme.styleInput(password);
        JComboBox<String> role = new JComboBox<>(new String[]{"kasir", "admin"});
        UiTheme.styleInput(role);
        if (existing != null) role.setSelectedItem(string(existing.get("peran")).toLowerCase());
        JTextField phone = new JTextField(existing == null ? "" : string(existing.get("telepon")), 22);
        UiTheme.styleInput(phone);
        JComboBox<StatusOption> active = new JComboBox<>(new StatusOption[]{new StatusOption(true, "Aktif"), new StatusOption(false, "Nonaktif")});
        UiTheme.styleInput(active);
        if (existing != null) active.setSelectedIndex(Boolean.TRUE.equals(existing.get("aktif")) ? 0 : 1);
        addField(form, "Nama Pegawai", name);
        addField(form, "Username", username);
        addField(form, existing == null ? "Password" : "Password Baru (opsional)", password);
        addField(form, "Peran", role);
        addField(form, "Nomor Telepon", phone);
        addField(form, "Status Aktif", active);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton cancel = button("Batal", Color.WHITE, TEXT);
        JButton save = button("Simpan", UiTheme.PRIMARY, Color.WHITE);
        cancel.addActionListener(event -> dialog.dispose());
        save.addActionListener(event -> savePegawai(dialog, existing, name, username, password, role, phone, active, save));
        buttons.add(cancel);
        buttons.add(save);
        JScrollPane formScroll = new JScrollPane(form);
        formScroll.setBorder(BorderFactory.createEmptyBorder());
        formScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        formScroll.getVerticalScrollBar().setUnitIncrement(18);
        dialog.add(formScroll, BorderLayout.CENTER);
        dialog.add(buttons, BorderLayout.SOUTH);
        UiTheme.fitDialogToScreen(dialog, this);
        dialog.setVisible(true);
    }

    private void addField(JPanel form, String label, java.awt.Component input) {
        JLabel fieldLabel = new JLabel(label);
        fieldLabel.setForeground(TEXT);
        form.add(fieldLabel);
        form.add(input);
    }

    private void savePegawai(JDialog dialog, Map<String, Object> existing, JTextField name,
            JTextField username, JPasswordField password, JComboBox<String> role, JTextField phone,
            JComboBox<StatusOption> active, JButton save) {
        if (!requireEmployeeManagement()) return;
        String employeeName = name.getText().trim();
        String employeeUsername = username.getText().trim();
        String enteredPassword = new String(password.getPassword());
        if (employeeName.isBlank() || employeeUsername.isBlank()) {
            JOptionPane.showMessageDialog(dialog, "Nama pegawai dan username wajib diisi.", "Validasi", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (existing == null && enteredPassword.isBlank()) {
            JOptionPane.showMessageDialog(dialog, "Password wajib diisi untuk pegawai baru.", "Validasi", JOptionPane.WARNING_MESSAGE);
            return;
        }
        StatusOption selectedStatus = (StatusOption) active.getSelectedItem();
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("namaPegawai", employeeName);
        request.put("username", employeeUsername);
        request.put("password", enteredPassword.isBlank() ? null : enteredPassword);
        request.put("peran", role.getSelectedItem().toString());
        String phoneNumber = phone.getText().trim();
        request.put("telepon", phoneNumber.isEmpty() ? null : phoneNumber);
        request.put("aktif", selectedStatus.active);
        save.setEnabled(false);
        apiClient.simpanPegawai(existing == null ? null : number(existing.get("idPegawai")), request)
                .whenComplete((saved, error) -> SwingUtilities.invokeLater(() -> {
                    save.setEnabled(true);
                    if (error != null) showApiError("Gagal menyimpan pegawai", error);
                    else {
                        dialog.dispose();
                        showSuccess(existing == null ? "Pegawai berhasil ditambahkan." : "Pegawai berhasil diperbarui.");
                        loadPegawai();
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

    private boolean requireEmployeeManagement() {
        if (RoleAccess.canManageEmployees(apiClient.sessionManager())) return true;
        RoleAccess.showDenied(this, "mengakses atau mengelola pegawai");
        return false;
    }

    private String string(Object value) { return value == null ? "" : value.toString(); }
    private int number(Object value) { return value instanceof Number n ? n.intValue() : Integer.parseInt(value.toString()); }

    private record StatusOption(boolean active, String label) {
        @Override public String toString() { return label; }
    }
}
