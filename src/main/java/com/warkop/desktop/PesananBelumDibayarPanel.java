package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.ListSelectionEvent;
import javax.swing.table.DefaultTableModel;

/** Shows and manages orders that are awaiting payment confirmation. */
public final class PesananBelumDibayarPanel extends JPanel {
    private static final Color TEXT = UiTheme.TEXT;
    private static final Color MUTED = UiTheme.MUTED;
    private static final DateTimeFormatter INPUT_DATE = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final DateTimeFormatter OUTPUT_DATE = DateTimeFormatter.ofPattern(
            "dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID"));

    private final ApiClient apiClient;
    private final NumberFormat currency = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID"));
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"ID Transaksi", "Tanggal dan Waktu", "Nama Kasir", "Nama Pesanan", "Total Pesanan", "Status Pembayaran"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(tableModel);
    private final JButton reloadButton = button("Muat Ulang", Color.WHITE, TEXT);
    private final JButton detailButton = button("Lihat Pesanan", UiTheme.ACCENT_SOFT, TEXT);
    private final JButton payButton = button("Bayar", UiTheme.PRIMARY, Color.WHITE);
    private final JButton cancelButton = button("Batalkan", UiTheme.DANGER, Color.WHITE);
    private final JLabel feedback = new JLabel("Memuat pesanan tertunda…");
    private List<Map<String, Object>> orders = new ArrayList<>();
    private boolean busy;

    public PesananBelumDibayarPanel(ApiClient apiClient) {
        this.apiClient = apiClient;
        if (!RoleAccess.canAccessSection(apiClient.sessionManager(), RoleAccess.PENDING_SALES)) {
            throw new SecurityException("Role Anda tidak diizinkan untuk membuka pesanan belum dibayar.");
        }
        currency.setMaximumFractionDigits(0);
        setLayout(new BorderLayout(0, 18));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        add(buildTableCard(), BorderLayout.CENTER);
        table.getSelectionModel().addListSelectionListener(this::selectionChanged);
        reloadButton.addActionListener(event -> loadOrders(null));
        detailButton.addActionListener(event -> showSelectedOrder());
        payButton.addActionListener(event -> choosePaymentMethod());
        cancelButton.addActionListener(event -> confirmCancellation());
        updateActionButtons();
        loadOrders(null);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(0, 16));
        header.setOpaque(false);
        JPanel titleGroup = new JPanel(new BorderLayout(0, 6));
        titleGroup.setOpaque(false);
        JLabel title = new JLabel("Pesanan Belum Dibayar");
        UiTheme.stylePageTitle(title);
        JLabel subtitle = new JLabel("Tinjau pembayaran atau batalkan pesanan yang masih tertunda.");
        UiTheme.stylePageSubtitle(subtitle);
        titleGroup.add(title, BorderLayout.NORTH);
        titleGroup.add(subtitle, BorderLayout.CENTER);
        header.add(titleGroup, BorderLayout.NORTH);

        JPanel actions = new JPanel(UiTheme.wrappingFlow(FlowLayout.RIGHT, 8, 6));
        actions.setOpaque(false);
        actions.add(detailButton);
        actions.add(payButton);
        actions.add(cancelButton);
        actions.add(reloadButton);
        header.add(actions, BorderLayout.SOUTH);
        return header;
    }

    private JPanel buildTableCard() {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setBackground(UiTheme.CARD);
        card.setBorder(UiTheme.cardBorder());
        UiTheme.styleTable(table);
        table.getColumnModel().getColumn(4).setCellRenderer(UiTheme.badgeRenderer());
        table.setAutoCreateRowSorter(true);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        card.add(scroll, BorderLayout.CENTER);
        UiTheme.styleFeedback(feedback);
        card.add(feedback, BorderLayout.SOUTH);
        return card;
    }

    private static JButton button(String text, Color background, Color foreground) {
        return UiTheme.button(text, background, foreground);
    }

    private CompletableFuture<Void> loadOrders(String messageAfterLoad) {
        Object selectedId = selectedOrderId();
        setBusy(true);
        setFeedback("Memuat daftar pesanan belum dibayar…", MUTED);
        CompletableFuture<Void> completion = new CompletableFuture<>();
        apiClient.getPenjualanMenungguPembayaran().whenComplete((items, error) -> SwingUtilities.invokeLater(() -> {
            setBusy(false);
            if (error != null) {
                showLoadError(error);
                completion.completeExceptionally(error);
                return;
            }
            orders = new ArrayList<>(items);
            renderOrders(selectedId);
            if (messageAfterLoad != null) {
                setFeedback(messageAfterLoad, UiTheme.SUCCESS);
            } else if (orders.isEmpty()) {
                setFeedback("Belum ada pesanan yang menunggu pembayaran.", MUTED);
            } else {
                setFeedback(orders.size() + " pesanan menunggu pembayaran.", MUTED);
            }
            completion.complete(null);
        }));
        return completion;
    }

    boolean canAutoRefresh() { return !busy; }

    CompletableFuture<?> refreshAutomatically() {
        return canAutoRefresh() ? loadOrders(null) : CompletableFuture.completedFuture(null);
    }

    private Object selectedOrderId() {
        int row = table.getSelectedRow();
        if (row < 0) return null;
        int modelRow = table.convertRowIndexToModel(row);
        return modelRow >= 0 && modelRow < orders.size() ? orders.get(modelRow).get("idPenjualan") : null;
    }

    private void renderOrders(Object selectedId) {
        tableModel.setRowCount(0);
        int restoredRow = -1;
        int row = 0;
        for (Map<String, Object> order : orders) {
            tableModel.addRow(new Object[]{order.get("idPenjualan"), formatDate(order.get("tanggalPenjualan")),
                value(order.get("namaPegawai")), OrderNames.fromSale(order),
                formatMoney(order.get("total")), paymentStatus(order)});
            if (selectedId != null && selectedId.equals(order.get("idPenjualan"))) restoredRow = row;
            row++;
        }
        if (restoredRow >= 0) {
            int viewRow = table.convertRowIndexToView(restoredRow);
            if (viewRow >= 0) table.setRowSelectionInterval(viewRow, viewRow);
        }
        updateActionButtons();
    }

    private String paymentStatus(Map<String, Object> order) {
        if (order.get("pembayaran") != null) return "Dibayar";
        String status = value(order.get("status"));
        if ("menunggu_pembayaran".equalsIgnoreCase(status)) return "Menunggu Pembayaran";
        return status.isBlank() ? "-" : status.replace('_', ' ');
    }

    private void choosePaymentMethod() {
        Map<String, Object> selected = selectedOrder();
        if (selected == null || busy) return;
        Object choice = JOptionPane.showInputDialog(this, "Pilih metode pembayaran:", "Konfirmasi Pembayaran",
                JOptionPane.QUESTION_MESSAGE, null, new String[]{"Tunai", "QRIS"}, "Tunai");
        if (!(choice instanceof String method)) return;

        long id = orderId(selected);
        String message = "Tunai".equals(method)
                ? "Konfirmasi pembayaran tunai untuk pesanan #" + id + "? Pastikan uang telah diterima."
                : "Sebelum mengonfirmasi QRIS, periksa bukti dan pastikan dana benar-benar masuk. "
                    + "Screenshot bukan verifikasi otomatis. Lanjutkan untuk pesanan #" + id + "?";
        int confirm = JOptionPane.showConfirmDialog(this, message, "Pastikan Pembayaran",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) return;

        setBusy(true);
        setFeedback("Mengonfirmasi pembayaran " + method + " untuk pesanan #" + id + "…", MUTED);
        apiClient.konfirmasiPembayaran(id, method).whenComplete((response, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                handleMutationError("konfirmasi pembayaran", error);
            } else {
                loadOrders("Pembayaran pesanan #" + id + " berhasil dikonfirmasi.");
            }
        }));
    }

    private void confirmCancellation() {
        Map<String, Object> selected = selectedOrder();
        if (selected == null || busy) return;
        long id = orderId(selected);
        int confirm = JOptionPane.showConfirmDialog(this,
                "Batalkan pesanan #" + id + "? Stok produk pada pesanan ini akan dikembalikan.",
                "Konfirmasi Pembatalan", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) return;

        setBusy(true);
        setFeedback("Membatalkan pesanan #" + id + "…", MUTED);
        apiClient.batalkanPenjualanTertunda(id).whenComplete((response, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                handleMutationError("pembatalan pesanan", error);
            } else {
                loadOrders("Pesanan #" + id + " berhasil dibatalkan; daftar telah diperbarui.");
            }
        }));
    }

    private void showSelectedOrder() {
        Map<String, Object> selected = selectedOrder();
        if (selected == null || busy) return;
        long id = orderId(selected);
        detailButton.setEnabled(false);
        setFeedback("Memuat produk pesanan #" + id + "…", MUTED);
        apiClient.getPenjualan(id).whenComplete((sale, error) -> SwingUtilities.invokeLater(() -> {
            Object currentId = selectedOrderId();
            detailButton.setEnabled(!busy && currentId != null);
            if (!(currentId instanceof Number number) || number.longValue() != id) {
                setFeedback("Pilihan pesanan berubah; detail lama tidak ditampilkan.", MUTED);
                return;
            }
            if (error != null) {
                showLoadError(error);
            } else {
                setFeedback("Detail produk pesanan #" + id + " berhasil dimuat.", UiTheme.SUCCESS);
                DetailPesananDialog.show(this, sale);
            }
        }));
    }

    private void handleMutationError(String action, Throwable error) {
        Throwable cause = unwrap(error);
        if (cause instanceof ApiClient.ApiException apiError) {
            int status = apiError.getStatusCode();
            if (status == 400) {
                setBusy(false);
                setFeedback("Validasi API gagal: " + apiError.getMessage(), UiTheme.DANGER);
            } else if (status == 403) {
                setBusy(false);
                setFeedback("Anda tidak memiliki akses untuk " + action + ". " + apiError.getMessage(), UiTheme.DANGER);
            } else if (status == 409) {
                loadOrders("Status pesanan sudah berubah. Daftar terbaru telah dimuat.");
            } else if (status >= 500) {
                loadOrders("Respons server tidak memastikan hasil tindakan. Daftar dimuat ulang; periksa status sebelum mencoba lagi.");
            } else {
                setBusy(false);
                setFeedback("Gagal " + action + " (HTTP " + status + "): " + apiError.getMessage(), UiTheme.DANGER);
            }
            return;
        }

        loadOrders("Koneksi terputus saat " + action + "; hasil belum diketahui. Daftar diperbarui. "
                + "Periksa status pesanan sebelum mencoba tindakan lagi.");
    }

    private void showLoadError(Throwable error) {
        Throwable cause = unwrap(error);
        if (cause instanceof ApiClient.ApiException apiError && apiError.getStatusCode() == 403) {
            setFeedback("Anda tidak memiliki akses untuk melihat pesanan tertunda. " + apiError.getMessage(), UiTheme.DANGER);
        } else if (cause instanceof ApiClient.ApiException apiError) {
            setFeedback("Gagal memuat pesanan (HTTP " + apiError.getStatusCode() + "): " + apiError.getMessage(), UiTheme.DANGER);
        } else {
            setFeedback("Gagal memuat pesanan: " + message(cause), UiTheme.DANGER);
        }
    }

    private Map<String, Object> selectedOrder() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0) {
            setFeedback("Pilih pesanan terlebih dahulu.", UiTheme.DANGER);
            return null;
        }
        int modelRow = table.convertRowIndexToModel(selectedRow);
        return modelRow >= 0 && modelRow < orders.size() ? orders.get(modelRow) : null;
    }

    private long orderId(Map<String, Object> order) {
        Object value = order.get("idPenjualan");
        if (value instanceof Number number) return number.longValue();
        throw new IllegalArgumentException("ID transaksi dari API tidak valid.");
    }

    private void selectionChanged(ListSelectionEvent event) {
        if (!event.getValueIsAdjusting()) updateActionButtons();
    }

    private void updateActionButtons() {
        boolean hasSelection = table.getSelectedRow() >= 0;
        detailButton.setEnabled(!busy && hasSelection);
        payButton.setEnabled(!busy && hasSelection);
        cancelButton.setEnabled(!busy && hasSelection);
        reloadButton.setEnabled(!busy);
    }

    private void setBusy(boolean value) {
        busy = value;
        updateActionButtons();
    }

    private String formatDate(Object value) {
        if (value == null) return "-";
        try {
            return LocalDateTime.parse(value.toString(), INPUT_DATE).format(OUTPUT_DATE);
        } catch (DateTimeParseException ignored) {
            return value.toString();
        }
    }

    private String formatMoney(Object value) {
        return value == null ? "-" : currency.format(new BigDecimal(value.toString()));
    }

    private String value(Object value) {
        return value == null ? "-" : value.toString();
    }

    private Throwable unwrap(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException)
                && cause.getCause() != null) cause = cause.getCause();
        return cause;
    }

    private String message(Throwable error) {
        return error.getMessage() == null ? error.toString() : error.getMessage();
    }

    private void setFeedback(String message, Color color) {
        feedback.setText(message);
        feedback.setForeground(color);
    }
}
