package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumn;

public class ProdukPanel extends JPanel {

    private static final Color TEXT = UiTheme.TEXT;
    private static final Color MUTED = UiTheme.MUTED;
    private final ApiClient apiClient;
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"ID Produk", "Nama Produk", "Kategori", "Harga", "Stok", "Status Aktif"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(tableModel);
    private final JTextField searchField = new JTextField(22);
    private final JLabel feedback = new JLabel(" ");
    private final JLabel resultCount = new JLabel("0");
    private final JLabel availableCount = new JLabel("0");
    private final JLabel unavailableCount = new JLabel("0");
    private List<Map<String, Object>> produkRows = new ArrayList<>();
    private boolean loadingProducts;
    private boolean busy;

    public ProdukPanel(ApiClient apiClient) {
        this.apiClient = apiClient;
        setLayout(new BorderLayout(0, 18));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        add(buildTableCard(), BorderLayout.CENTER);
        loadProduk(false);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(0, 16));
        header.setOpaque(false);
        JPanel titleGroup = new JPanel(new BorderLayout(0, 6));
        titleGroup.setOpaque(false);
        JLabel title = new JLabel("Produk");
        UiTheme.stylePageTitle(title);
        JLabel subtitle = new JLabel("Kelola katalog produk, harga, dan ketersediaan stok.");
        UiTheme.stylePageSubtitle(subtitle);
        titleGroup.add(title, BorderLayout.NORTH);
        titleGroup.add(subtitle, BorderLayout.CENTER);
        header.add(titleGroup, BorderLayout.NORTH);

        JPanel summary = new JPanel(new GridLayout(1, 3, 10, 0));
        summary.setOpaque(false);
        summary.add(summaryCard("Hasil menu", resultCount));
        summary.add(summaryCard("Tersedia", availableCount));
        summary.add(summaryCard("Stok habis / nonaktif", unavailableCount));
        header.add(summary, BorderLayout.CENTER);

        JPanel toolbar = new JPanel();
        toolbar.setLayout(new javax.swing.BoxLayout(toolbar, javax.swing.BoxLayout.Y_AXIS));
        toolbar.setOpaque(false);
        JPanel search = new JPanel(UiTheme.wrappingFlow(FlowLayout.LEFT, 8, 6));
        search.setOpaque(false);
        JLabel searchLabel = new JLabel("Cari nama:");
        searchLabel.setForeground(TEXT);
        searchLabel.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        searchField.setPreferredSize(new Dimension(235, 36));
        UiTheme.styleInput(searchField);
        JButton searchButton = button("Cari", UiTheme.ACCENT_SOFT, UiTheme.TEXT);
        searchButton.setForeground(UiTheme.TEXT);
        searchButton.addActionListener(event -> searchProduk());
        searchField.addActionListener(event -> searchProduk());
        search.add(searchLabel);
        search.add(searchField);
        search.add(searchButton);
        toolbar.add(search);

        JPanel actions = new JPanel(UiTheme.wrappingFlow(FlowLayout.LEFT, 8, 6));
        actions.setOpaque(false);
        JButton refresh = button("Refresh", Color.WHITE, UiTheme.TEXT);
        refresh.addActionListener(event -> loadProduk(false));
        if (canManageProducts()) {
            JButton add = button("Tambah Produk", UiTheme.COFFEE, new Color(0xFFFFFF));
            JButton edit = button("Edit Produk", Color.WHITE, UiTheme.TEXT);
            JButton delete = button("Hapus Produk", UiTheme.DANGER, Color.WHITE);
            add.addActionListener(event -> openForm(null));
            edit.addActionListener(event -> editSelected());
            delete.addActionListener(event -> deleteSelected());
            actions.add(add);
            actions.add(edit);
            actions.add(delete);
        }
        actions.add(refresh);
        toolbar.add(actions);
        header.add(toolbar, BorderLayout.SOUTH);
        return header;
    }

    private JPanel buildTableCard() {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setBackground(UiTheme.CARD);
        card.setBorder(UiTheme.cardBorder());
        UiTheme.styleTable(table);
        table.getColumnModel().getColumn(5).setCellRenderer(UiTheme.badgeRenderer());
        configureProductColumns();
        table.setAutoCreateRowSorter(true);
        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        card.add(scrollPane, BorderLayout.CENTER);
        UiTheme.styleFeedback(feedback);
        card.add(feedback, BorderLayout.SOUTH);
        return card;
    }

    private void configureProductColumns() {
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        int[] preferred = {80, 220, 160, 130, 70, 105};
        int[] minimum = {54, 105, 90, 95, 52, 74};
        for (int i = 0; i < table.getColumnCount(); i++) {
            TableColumn column = table.getColumnModel().getColumn(i);
            column.setPreferredWidth(preferred[i]);
            column.setMinWidth(minimum[i]);
            if (i != 5 && column.getCellRenderer() instanceof DefaultTableCellRenderer renderer) {
                renderer.setHorizontalAlignment(SwingConstants.CENTER);
            }
            DefaultTableCellRenderer header = new DefaultTableCellRenderer();
            header.setFont(new Font("Segoe UI", Font.BOLD, 12));
            header.setForeground(UiTheme.TEXT);
            header.setBackground(UiTheme.TABLE_HEADER);
            header.setHorizontalAlignment(SwingConstants.CENTER);
            header.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
            column.setHeaderRenderer(header);
        }
    }

    private JButton button(String text, Color background, Color foreground) {
        return UiTheme.button(text, background, foreground);
    }

    private CompletableFuture<Void> loadProduk(boolean search) {
        return loadProduk(search, false);
    }

    private CompletableFuture<Void> loadProduk(boolean search, boolean automatic) {
        if (loadingProducts) return CompletableFuture.completedFuture(null);
        loadingProducts = true;
        Object selectedId = selectedProductId();
        setBusy(true, search ? "Mencari produk…" : "Memuat produk…");
        CompletableFuture<Void> completion = new CompletableFuture<>();
        (search ? apiClient.cariProduk(searchField.getText().trim()) : apiClient.getProduk())
                .whenComplete((items, error) -> SwingUtilities.invokeLater(() -> {
                    if (error != null) {
                        if (automatic) {
                            feedback.setText("Gagal memuat produk. " + errorMessage(error));
                            feedback.setForeground(UiTheme.DANGER);
                        } else showApiError("Gagal memuat produk", error);
                    }
                    else {
                        produkRows = items;
                        renderRows(items);
                        updateSummary(items);
                        restoreProductSelection(selectedId);
                        feedback.setText(items.size() + " produk ditemukan.");
                        feedback.setForeground(MUTED);
                    }
                    loadingProducts = false;
                    setBusy(false, " ");
                    if (error == null) completion.complete(null);
                    else completion.completeExceptionally(error);
                }));
        return completion;
    }

    private JPanel summaryCard(String title, JLabel value) {
        JPanel card = new JPanel(new BorderLayout(0, 5));
        card.setBackground(UiTheme.CARD);
        card.setBorder(UiTheme.innerCardBorder());
        JLabel label = new JLabel(title);
        label.setForeground(MUTED);
        label.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        value.setForeground(UiTheme.PRIMARY);
        value.setFont(new Font("Segoe UI", Font.BOLD, 20));
        card.add(label, BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        return card;
    }

    private void updateSummary(List<Map<String, Object>> rows) {
        long available = rows.stream().filter(row -> Boolean.TRUE.equals(row.get("aktif")))
                .filter(row -> number(row.get("stok")) > 0).count();
        resultCount.setText(Integer.toString(rows.size()));
        availableCount.setText(Long.toString(available));
        unavailableCount.setText(Long.toString(rows.size() - available));
    }

    boolean canAutoRefresh() { return !loadingProducts && !busy; }

    CompletableFuture<?> refreshAutomatically() {
        if (!canAutoRefresh()) return CompletableFuture.completedFuture(null);
        return loadProduk(!searchField.getText().isBlank(), true);
    }

    private Object selectedProductId() {
        int selected = table.getSelectedRow();
        if (selected < 0) return null;
        int row = table.convertRowIndexToModel(selected);
        return row >= 0 && row < produkRows.size() ? produkRows.get(row).get("idProduk") : null;
    }

    private void restoreProductSelection(Object id) {
        if (id == null) return;
        for (int row = 0; row < produkRows.size(); row++) {
            if (id.equals(produkRows.get(row).get("idProduk"))) {
                int viewRow = table.convertRowIndexToView(row);
                if (viewRow >= 0) table.setRowSelectionInterval(viewRow, viewRow);
                return;
            }
        }
    }

    private void searchProduk() {
        String name = searchField.getText().trim();
        if (name.isBlank()) loadProduk(false);
        else loadProduk(true);
    }

    private void renderRows(List<Map<String, Object>> items) {
        tableModel.setRowCount(0);
        NumberFormat currency = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID"));
        currency.setMaximumFractionDigits(0);
        for (Map<String, Object> item : items) {
            Object price = item.get("harga");
            String formattedPrice = price == null ? "-" : currency.format(new BigDecimal(price.toString()));
            Object active = item.get("aktif");
            String activeText = Boolean.TRUE.equals(active) ? "Aktif" : Boolean.FALSE.equals(active) ? "Nonaktif" : "-";
            tableModel.addRow(new Object[]{item.get("idProduk"), item.get("namaProduk"), item.get("namaKategori"),
                formattedPrice, item.get("stok"), activeText});
        }
    }

    private void editSelected() {
        if (!requireProductManagement()) return;
        int selected = table.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Pilih produk yang akan diedit.", "Produk", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selected);
        openForm(produkRows.get(modelRow));
    }

    private void deleteSelected() {
        if (!requireProductManagement()) return;
        int selected = table.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Pilih produk yang akan dihapus.", "Produk", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selected);
        Map<String, Object> selectedProduct = produkRows.get(modelRow);
        int confirm = JOptionPane.showConfirmDialog(this,
                "Hapus produk ‘" + selectedProduct.get("namaProduk") + "’?", "Konfirmasi hapus",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) return;
        setBusy(true, "Menghapus produk…");
        apiClient.hapusProduk(((Number) selectedProduct.get("idProduk")).intValue())
                .whenComplete((ignored, error) -> SwingUtilities.invokeLater(() -> {
                    if (error != null) showApiError("Gagal menghapus produk", error);
                    else loadProduk(false);
                    setBusy(false, " ");
                }));
    }

    private void openForm(Map<String, Object> product) {
        if (!requireProductManagement()) return;
        setBusy(true, "Memuat kategori…");
        apiClient.getKategori().whenComplete((categories, error) -> SwingUtilities.invokeLater(() -> {
            setBusy(false, " ");
            if (error != null) {
                showApiError("Gagal memuat kategori", error);
                return;
            }
            if (categories.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Belum ada kategori. Tambahkan kategori terlebih dahulu.",
                        "Kategori tidak tersedia", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            showProductDialog(product, categories);
        }));
    }

    private void showProductDialog(Map<String, Object> product, List<Map<String, Object>> categories) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this),
                product == null ? "Tambah Produk" : "Edit Produk", JDialog.ModalityType.APPLICATION_MODAL);
        UiTheme.styleDialog(dialog);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        JPanel form = new JPanel(new GridLayout(0, 2, 12, 12));
        form.setBorder(BorderFactory.createEmptyBorder(20, 20, 14, 20));
        JTextField name = new JTextField(product == null ? "" : string(product.get("namaProduk")), 22);
        UiTheme.styleInput(name);
        JComboBox<CategoryOption> category = new JComboBox<>();
        UiTheme.styleInput(category);
        for (Map<String, Object> item : categories) {
            category.addItem(new CategoryOption(number(item.get("idKategori")), string(item.get("namaKategori"))));
        }
        if (product != null) {
            int selectedCategory = number(product.get("idKategori"));
            for (int i = 0; i < category.getItemCount(); i++) {
                if (category.getItemAt(i).id == selectedCategory) category.setSelectedIndex(i);
            }
        }
        JTextField price = new JTextField(product == null ? "" : string(product.get("harga")), 22);
        UiTheme.styleInput(price);
        JTextField stock = new JTextField(product == null ? "" : string(product.get("stok")), 22);
        UiTheme.styleInput(stock);
        JComboBox<StatusOption> active = new JComboBox<>(new StatusOption[]{new StatusOption(true, "Aktif"), new StatusOption(false, "Nonaktif")});
        UiTheme.styleInput(active);
        if (product != null) active.setSelectedIndex(Boolean.TRUE.equals(product.get("aktif")) ? 0 : 1);
        addField(form, "Nama Produk", name);
        addField(form, "Kategori", category);
        addField(form, "Harga", price);
        addField(form, "Stok", stock);
        addField(form, "Status Aktif", active);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton cancel = button("Batal", Color.WHITE, UiTheme.TEXT);
        JButton save = button("Simpan", UiTheme.PRIMARY, new Color(0xFFFFFF));
        cancel.addActionListener(event -> dialog.dispose());
        save.addActionListener(event -> saveProduct(dialog, product, name, category, price, stock, active, save));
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

    private void saveProduct(JDialog dialog, Map<String, Object> product, JTextField name,
            JComboBox<CategoryOption> category, JTextField price, JTextField stock,
            JComboBox<StatusOption> active, JButton saveButton) {
        if (!requireProductManagement()) return;
        try {
            String productName = name.getText().trim();
            if (productName.isBlank()) throw new IllegalArgumentException("Nama produk wajib diisi.");
            BigDecimal productPrice = new BigDecimal(price.getText().trim().replace(',', '.'));
            if (productPrice.compareTo(BigDecimal.ZERO) <= 0) throw new IllegalArgumentException("Harga harus lebih dari 0.");
            int productStock = Integer.parseInt(stock.getText().trim());
            if (productStock < 0) throw new IllegalArgumentException("Stok tidak boleh negatif.");
            CategoryOption selectedCategory = (CategoryOption) category.getSelectedItem();
            if (selectedCategory == null) throw new IllegalArgumentException("Kategori wajib dipilih.");
            StatusOption selectedStatus = (StatusOption) active.getSelectedItem();
            Map<String, Object> request = new LinkedHashMap<>();
            request.put("idKategori", selectedCategory.id);
            request.put("namaProduk", productName);
            request.put("harga", productPrice);
            request.put("stok", productStock);
            request.put("aktif", selectedStatus.active);
            saveButton.setEnabled(false);
            apiClient.simpanProduk(product == null ? null : number(product.get("idProduk")), request)
                    .whenComplete((saved, error) -> SwingUtilities.invokeLater(() -> {
                        saveButton.setEnabled(true);
                        if (error != null) showApiError("Gagal menyimpan produk", error);
                        else {
                            dialog.dispose();
                            searchField.setText("");
                            loadProduk(false);
                        }
                    }));
        } catch (NumberFormatException error) {
            JOptionPane.showMessageDialog(dialog, "Harga dan stok harus berupa angka yang valid.", "Validasi", JOptionPane.WARNING_MESSAGE);
        } catch (IllegalArgumentException error) {
            JOptionPane.showMessageDialog(dialog, error.getMessage(), "Validasi", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void setBusy(boolean busy, String message) {
        this.busy = busy;
        if (!message.isBlank()) {
            feedback.setText(message);
            feedback.setForeground(MUTED);
        }
    }

    private String errorMessage(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException)
                && cause.getCause() != null) cause = cause.getCause();
        return cause instanceof ApiClient.ApiException apiError
                ? "HTTP " + apiError.getStatusCode() + ": " + apiError.getMessage()
                : cause.getMessage() == null ? cause.toString() : cause.getMessage();
    }

    private boolean canManageProducts() {
        return RoleAccess.canManageProducts(apiClient.sessionManager());
    }

    private boolean requireProductManagement() {
        if (canManageProducts()) return true;
        RoleAccess.showDenied(this, "mengelola produk");
        return false;
    }

    private void showApiError(String title, Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException) && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause instanceof ApiClient.ApiException apiError
                ? "HTTP " + apiError.getStatusCode() + ": " + apiError.getMessage()
                : cause.getMessage() == null ? cause.toString() : cause.getMessage();
        feedback.setText(title + ".");
        feedback.setForeground(UiTheme.DANGER);
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.ERROR_MESSAGE);
    }

    private String string(Object value) { return value == null ? "" : value.toString(); }
    private int number(Object value) { return value instanceof Number n ? n.intValue() : Integer.parseInt(value.toString()); }

    private record CategoryOption(int id, String name) {
        @Override public String toString() { return name; }
    }

    private record StatusOption(boolean active, String name) {
        @Override public String toString() { return name; }
    }
}
