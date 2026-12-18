package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicLong;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JComboBox;
import javax.swing.JSpinner;
import javax.swing.SpinnerDateModel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import javax.swing.event.ListSelectionEvent;

public class RiwayatTransaksiPanel extends JPanel {

    private static final Color TEXT = UiTheme.TEXT;
    private static final Color MUTED = UiTheme.MUTED;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Jakarta");
    private final ApiClient apiClient;
    private final NumberFormat currency = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID"));
    private final DateTimeFormatter inputDate = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private final DateTimeFormatter outputDate = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID"));
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"ID Penjualan", "Tanggal Penjualan", "Nama Pegawai/Kasir", "Nama Pesanan", "Total", "Status", "Metode Pembayaran"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(tableModel);
    private final JButton detailsButton = button("Lihat Pesanan", UiTheme.PRIMARY, Color.WHITE);
    private final JTextField searchField = new JTextField(14);
    private final JComboBox<String> statusFilter = new JComboBox<>(new String[]{
        "Semua Status", "Lunas", "Belum Dibayar", "Dibatalkan"});
    private final JComboBox<String> dateFilter = new JComboBox<>(new String[]{
        "Semua Tanggal", "Satu Tanggal", "Rentang Tanggal"});
    private final JComboBox<String> sortOrder = new JComboBox<>(new String[]{
        "Terbaru ke Terlama", "Terlama ke Terbaru"});
    private final JSpinner startDate = dateSpinner();
    private final JSpinner endDate = dateSpinner();
    private final JButton applyFilterButton = button("Terapkan Filter", UiTheme.PRIMARY, Color.WHITE);
    private final JButton resetFilterButton = button("Reset Filter", UiTheme.ACCENT_SOFT, TEXT);
    private final JButton refreshButton = button("Refresh", Color.WHITE, TEXT);
    private final JLabel feedback = new JLabel(" ");
    private List<Map<String, Object>> transactions = List.of();
    private List<Map<String, Object>> visibleTransactions = new ArrayList<>();
    private final AtomicLong loadVersion = new AtomicLong();
    private final AtomicLong filterVersion = new AtomicLong();
    private boolean loadingTransactions;

    public RiwayatTransaksiPanel(ApiClient apiClient) {
        this.apiClient = apiClient;
        currency.setMaximumFractionDigits(0);
        setLayout(new BorderLayout(0, 18));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        add(buildTableCard(), BorderLayout.CENTER);
        detailsButton.setEnabled(false);
        table.getSelectionModel().addListSelectionListener(this::updateDetailsButtonState);
        loadTransactions();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(0, 16));
        header.setOpaque(false);
        JPanel titleGroup = new JPanel(new BorderLayout(0, 6));
        titleGroup.setOpaque(false);
        JLabel title = new JLabel("Riwayat Transaksi");
        UiTheme.stylePageTitle(title);
        JLabel subtitle = new JLabel("Lihat transaksi yang telah tercatat dan rincian pembayarannya.");
        UiTheme.stylePageSubtitle(subtitle);
        titleGroup.add(title, BorderLayout.NORTH);
        titleGroup.add(subtitle, BorderLayout.CENTER);
        header.add(titleGroup, BorderLayout.NORTH);

        JPanel actions = new JPanel();
        actions.setLayout(new javax.swing.BoxLayout(actions, javax.swing.BoxLayout.Y_AXIS));
        actions.setOpaque(false);
        JPanel searchAndStatus = new JPanel(UiTheme.responsiveGrid(190, 8, 8, 3));
        searchAndStatus.setOpaque(false);
        UiTheme.styleInput(searchField);
        JButton search = button("Cari", UiTheme.ACCENT_SOFT, TEXT);
        search.setForeground(TEXT);
        search.addActionListener(event -> applyFilters());
        searchField.addActionListener(event -> applyFilters());
        UiTheme.styleInput(statusFilter);
        UiTheme.styleInput(sortOrder);
        UiTheme.styleDetailActionButton(detailsButton);
        detailsButton.addActionListener(event -> showSelectedDetail());
        refreshButton.addActionListener(event -> loadTransactions());
        JPanel searchGroup = labeledControl("Cari transaksi", searchField);
        JPanel searchActions = new JPanel(UiTheme.wrappingFlow(FlowLayout.LEFT, 6, 6));
        searchActions.setOpaque(false);
        searchActions.add(search);
        searchActions.add(detailsButton);
        searchActions.add(refreshButton);
        searchAndStatus.add(searchGroup);
        searchAndStatus.add(labeledControl("Status", statusFilter));
        searchAndStatus.add(labeledControl("Urutan", sortOrder));
        searchAndStatus.add(searchActions);

        JPanel dateControls = new JPanel(UiTheme.responsiveGrid(190, 8, 8, 3));
        dateControls.setOpaque(false);
        UiTheme.styleInput(dateFilter);
        configureDateSpinner(startDate);
        configureDateSpinner(endDate);
        applyFilterButton.addActionListener(event -> applyFilters());
        resetFilterButton.addActionListener(event -> resetFilters());
        dateFilter.addActionListener(event -> updateDateControls());
        dateControls.add(labeledControl("Jenis tanggal", dateFilter));
        JPanel dateRange = new JPanel(UiTheme.wrappingFlow(FlowLayout.LEFT, 6, 6));
        dateRange.setOpaque(false);
        JLabel toLabel = new JLabel("s.d.");
        toLabel.setForeground(MUTED);
        dateRange.add(startDate);
        dateRange.add(toLabel);
        dateRange.add(endDate);
        dateControls.add(labeledControl("Periode", dateRange));
        JPanel filterActions = new JPanel(UiTheme.wrappingFlow(FlowLayout.LEFT, 6, 6));
        filterActions.setOpaque(false);
        filterActions.add(applyFilterButton);
        filterActions.add(resetFilterButton);
        dateControls.add(filterActions);
        actions.add(searchAndStatus);
        actions.add(dateControls);
        updateDateControls();
        header.add(actions, BorderLayout.SOUTH);
        return header;
    }

    private JPanel labeledControl(String labelText, java.awt.Component control) {
        JPanel group = new JPanel(new BorderLayout(0, 4));
        group.setOpaque(false);
        JLabel label = new JLabel(labelText);
        label.setForeground(MUTED);
        label.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        group.add(label, BorderLayout.NORTH);
        group.add(control, BorderLayout.CENTER);
        return group;
    }

    private static JSpinner dateSpinner() {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Date value = Date.from(today.atStartOfDay(BUSINESS_ZONE).toInstant());
        return new JSpinner(new SpinnerDateModel(value, null, null, java.util.Calendar.DAY_OF_MONTH));
    }

    private void configureDateSpinner(JSpinner spinner) {
        JSpinner.DateEditor editor = new JSpinner.DateEditor(spinner, "dd MMM yyyy");
        editor.getFormat().setTimeZone(TimeZone.getTimeZone(BUSINESS_ZONE));
        spinner.setEditor(editor);
        UiTheme.styleInput(editor.getTextField());
    }

    private void updateDateControls() {
        String mode = (String) dateFilter.getSelectedItem();
        boolean hasDate = "Satu Tanggal".equals(mode) || "Rentang Tanggal".equals(mode);
        boolean range = "Rentang Tanggal".equals(mode);
        startDate.setVisible(hasDate);
        endDate.setVisible(range);
        for (java.awt.Component component : ((JPanel) startDate.getParent()).getComponents()) {
            if (component instanceof JLabel label && "s.d.".equals(label.getText())) label.setVisible(range);
        }
        revalidate();
        repaint();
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

    private CompletableFuture<Void> loadTransactions() {
        return loadTransactions(false);
    }

    private CompletableFuture<Void> loadTransactions(boolean automatic) {
        if (loadingTransactions) return CompletableFuture.completedFuture(null);
        loadingTransactions = true;
        Object selectedId = selectedTransactionId();
        long requestId = loadVersion.incrementAndGet();
        filterVersion.incrementAndGet();
        setFeedback("Memuat riwayat transaksi…", MUTED);
        CompletableFuture<Void> completion = new CompletableFuture<>();
        apiClient.getRiwayatPenjualan().whenComplete((items, error) -> SwingUtilities.invokeLater(() -> {
            if (loadVersion.get() != requestId) {
                loadingTransactions = false;
                completion.complete(null);
                return;
            }
            if (error != null) {
                if (automatic) {
                    setFeedback("Gagal memuat riwayat transaksi: " + errorMessage(error), UiTheme.DANGER);
                } else showApiError("Gagal memuat riwayat transaksi", error);
                loadingTransactions = false;
                completion.completeExceptionally(error);
                return;
            }
            transactions = List.copyOf(items);
            applyFilters(selectedId).whenComplete((ignored, filterError) -> {
                loadingTransactions = false;
                if (filterError == null) completion.complete(null);
                else completion.completeExceptionally(filterError);
            });
        }));
        return completion;
    }

    boolean canAutoRefresh() { return !loadingTransactions; }

    CompletableFuture<?> refreshAutomatically() {
        return canAutoRefresh() ? loadTransactions(true) : CompletableFuture.completedFuture(null);
    }

    private Object selectedTransactionId() {
        int selected = table.getSelectedRow();
        if (selected < 0) return null;
        int modelRow = table.convertRowIndexToModel(selected);
        return modelRow >= 0 && modelRow < visibleTransactions.size()
                ? visibleTransactions.get(modelRow).get("idPenjualan") : null;
    }

    private CompletableFuture<Void> applyFilters() {
        return applyFilters(null);
    }

    private CompletableFuture<Void> applyFilters(Object selectedId) {
        LocalDate from = selectedDate(startDate);
        LocalDate to = selectedDate(endDate);
        FilterDateMode dateMode = switch (String.valueOf(dateFilter.getSelectedItem())) {
            case "Satu Tanggal" -> FilterDateMode.SINGLE;
            case "Rentang Tanggal" -> FilterDateMode.RANGE;
            default -> FilterDateMode.NONE;
        };
        if (dateMode == FilterDateMode.RANGE && from.isAfter(to)) {
            setFeedback("Tanggal mulai tidak boleh melewati tanggal selesai.", UiTheme.DANGER);
            return CompletableFuture.completedFuture(null);
        }
        TransactionStatus status = switch (String.valueOf(statusFilter.getSelectedItem())) {
            case "Lunas" -> TransactionStatus.PAID;
            case "Belum Dibayar" -> TransactionStatus.PENDING;
            case "Dibatalkan" -> TransactionStatus.CANCELED;
            default -> TransactionStatus.ALL;
        };
        boolean newestFirst = sortOrder.getSelectedIndex() == 0;
        String query = searchField.getText().trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> snapshot = transactions;
        long requestId = filterVersion.incrementAndGet();
        setFeedback("Menerapkan filter…", MUTED);
        CompletableFuture<Void> completion = new CompletableFuture<>();
        CompletableFuture.supplyAsync(() -> filterTransactions(snapshot, query, status, dateMode,
                from, to, newestFirst)).whenComplete((filtered, error) -> SwingUtilities.invokeLater(() -> {
            if (filterVersion.get() != requestId) {
                completion.complete(null);
                return;
            }
            if (error != null) {
                showError("Gagal menerapkan filter: " + error.getMessage());
                completion.completeExceptionally(error);
                return;
            }
            renderTransactions(filtered, selectedId);
            completion.complete(null);
        }));
        return completion;
    }

    private LocalDate selectedDate(JSpinner spinner) {
        return ((Date) spinner.getValue()).toInstant().atZone(BUSINESS_ZONE).toLocalDate();
    }

    private void resetFilters() {
        searchField.setText("");
        statusFilter.setSelectedIndex(0);
        sortOrder.setSelectedIndex(0);
        dateFilter.setSelectedIndex(0);
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Date value = Date.from(today.atStartOfDay(BUSINESS_ZONE).toInstant());
        startDate.setValue(value);
        endDate.setValue(value);
        updateDateControls();
        applyFilters();
    }

    static List<Map<String, Object>> filterTransactions(List<Map<String, Object>> source, String query,
            TransactionStatus status, FilterDateMode dateMode, LocalDate from, LocalDate to,
            boolean newestFirst) {
        if (dateMode == FilterDateMode.RANGE && (from == null || to == null || from.isAfter(to))) {
            throw new IllegalArgumentException("Rentang tanggal tidak valid.");
        }
        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> item : source) {
            if (!matchesStatus(item, status)) continue;
            if (query != null && !query.isBlank() && !transactionSearchText(item).contains(query.toLowerCase(Locale.ROOT))) continue;
            if (dateMode != FilterDateMode.NONE) {
                LocalDate transactionDate = effectiveDate(item);
                if (transactionDate == null) continue;
                if (dateMode == FilterDateMode.SINGLE && !transactionDate.equals(from)) continue;
                if (dateMode == FilterDateMode.RANGE
                        && (transactionDate.isBefore(from) || transactionDate.isAfter(to))) continue;
            }
            filtered.add(item);
        }
        Comparator<LocalDate> dateOrder = newestFirst
                ? Comparator.nullsLast(Comparator.reverseOrder())
                : Comparator.nullsLast(Comparator.naturalOrder());
        Comparator<Map<String, Object>> idOrder = newestFirst
                ? Comparator.comparingLong(RiwayatTransaksiPanel::idOrder).reversed()
                : Comparator.comparingLong(RiwayatTransaksiPanel::idOrder);
        filtered.sort(Comparator.comparing(RiwayatTransaksiPanel::effectiveDate, dateOrder).thenComparing(idOrder));
        return List.copyOf(filtered);
    }

    private static boolean matchesStatus(Map<String, Object> item, TransactionStatus status) {
        String actual = value(item.get("status")).toLowerCase(Locale.ROOT);
        return switch (status) {
            case ALL -> true;
            case PAID -> "selesai".equals(actual);
            case PENDING -> "menunggu_pembayaran".equals(actual);
            case CANCELED -> "dibatalkan".equals(actual);
        };
    }

    private static String transactionSearchText(Map<String, Object> item) {
        Object payment = item.get("pembayaran");
        Object method = payment instanceof Map<?, ?> map ? map.get("metode") : null;
        return String.join(" ", value(item.get("idPenjualan")), value(item.get("namaPegawai")),
                value(item.get("status")), displayStatus(item.get("status")), paymentDisplay(item, method))
                .toLowerCase(Locale.ROOT);
    }

    private static LocalDate effectiveDate(Map<String, Object> item) {
        LocalDateTime timestamp;
        if ("selesai".equalsIgnoreCase(value(item.get("status")))) {
            Object payment = item.get("pembayaran");
            Object date = payment instanceof Map<?, ?> map ? map.get("tanggalPembayaran") : null;
            timestamp = parseDateTime(date);
        } else {
            timestamp = parseDateTime(item.get("tanggalPenjualan"));
        }
        return timestamp == null ? null : timestamp.atZone(BUSINESS_ZONE).toLocalDate();
    }

    private static LocalDateTime parseDateTime(Object value) {
        if (value == null) return null;
        String text = value.toString();
        try {
            return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (DateTimeParseException localFailure) {
            try {
                return OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                        .atZoneSameInstant(BUSINESS_ZONE).toLocalDateTime();
            } catch (DateTimeParseException invalid) {
                return null;
            }
        }
    }

    private static long idOrder(Map<String, Object> item) {
        Object id = item.get("idPenjualan");
        return id instanceof Number number ? number.longValue() : Long.MIN_VALUE;
    }

    enum FilterDateMode { NONE, SINGLE, RANGE }
    enum TransactionStatus { ALL, PAID, PENDING, CANCELED }

    private static String value(Object value) {
        return value == null ? "" : value.toString();
    }

    private void renderTransactions(List<Map<String, Object>> items, Object selectedId) {
        visibleTransactions = new ArrayList<>(items);
        tableModel.setRowCount(0);
        if (table.getRowSorter() != null) table.getRowSorter().setSortKeys(null);
        for (Map<String, Object> item : items) {
            Object payment = item.get("pembayaran");
            Object method = payment instanceof Map<?, ?> map ? map.get("metode") : null;
            tableModel.addRow(new Object[]{item.get("idPenjualan"), formatDate(item.get("tanggalPenjualan")),
                item.get("namaPegawai"), OrderNames.fromSale(item), formatMoney(item.get("total")), displayStatus(item.get("status")),
                paymentDisplay(item, method)});
        }
        if (selectedId != null) {
            for (int row = 0; row < visibleTransactions.size(); row++) {
                if (selectedId.equals(visibleTransactions.get(row).get("idPenjualan"))) {
                    int viewRow = table.convertRowIndexToView(row);
                    if (viewRow >= 0) table.setRowSelectionInterval(viewRow, viewRow);
                    break;
                }
            }
        }
        if (transactions.isEmpty()) setFeedback("Belum ada data transaksi.", MUTED);
        else if (items.isEmpty()) setFeedback("Tidak ada transaksi yang cocok.", MUTED);
        else setFeedback(items.size() + " transaksi ditampilkan.", UiTheme.SUCCESS);
    }

    private void showSelectedDetail() {
        int selected = table.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Pilih transaksi yang ingin dilihat detailnya.",
                    "Riwayat Transaksi", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selected);
        Map<String, Object> selectedTransaction = visibleTransactions.get(modelRow);
        Object idValue = selectedTransaction.get("idPenjualan");
        if (!(idValue instanceof Number id)) {
            showError("ID penjualan dari API tidak valid.");
            return;
        }
        setFeedback("Memuat detail transaksi #" + id + "…", MUTED);
        apiClient.getPenjualan(id.longValue()).whenComplete((detail, error) -> SwingUtilities.invokeLater(() -> {
            Object currentSelection = selectedTransactionId();
            if (!(currentSelection instanceof Number currentId) || currentId.longValue() != id.longValue()) {
                setFeedback("Pilihan transaksi berubah; detail lama tidak ditampilkan.", MUTED);
                return;
            }
            if (error != null) showApiError("Gagal memuat detail transaksi", error);
            else {
                setFeedback("Detail transaksi #" + id + " berhasil dimuat.", UiTheme.SUCCESS);
                DetailPesananDialog.show(this, detail);
            }
        }));
    }

    private void updateDetailsButtonState(ListSelectionEvent event) {
        if (!event.getValueIsAdjusting()) {
            detailsButton.setEnabled(table.getSelectedRow() >= 0);
        }
    }

    private void showDetailDialog(Map<String, Object> transaction) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this),
                "Detail Transaksi #" + transaction.get("idPenjualan"), JDialog.ModalityType.APPLICATION_MODAL);
        UiTheme.styleDialog(dialog);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setLayout(new BorderLayout(0, 12));
        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(18, 20, 8, 20));
        JPanel info = new JPanel(new GridLayout(0, 2, 12, 8));
        info.setOpaque(false);
        addInfo(info, "ID Penjualan", transaction.get("idPenjualan"));
        addInfo(info, "Tanggal Penjualan", formatDate(transaction.get("tanggalPenjualan")));
        addInfo(info, "Nama Pegawai", transaction.get("namaPegawai"));
        addInfo(info, "Status", displayStatus(transaction.get("status")));

        DefaultTableModel detailModel = new DefaultTableModel(
                new Object[]{"ID Produk", "Nama Produk", "Kuantitas", "Harga Satuan", "Subtotal"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        Object detailsValue = transaction.get("detail");
        if (detailsValue instanceof List<?> details) {
            for (Object value : details) {
                if (!(value instanceof Map<?, ?> item)) continue;
                detailModel.addRow(new Object[]{item.get("idProduk"), item.get("namaProduk"), item.get("kuantitas"),
                    formatMoney(item.get("hargaSatuan")), formatMoney(item.get("subtotal"))});
            }
        }
        JTable detailTable = new JTable(detailModel);
        styleDetailTable(detailTable);
        JScrollPane detailScroll = new JScrollPane(detailTable);
        detailScroll.setPreferredSize(new Dimension(1, 180));
        detailScroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));

        JPanel paymentPanel = new JPanel(new BorderLayout(0, 8));
        paymentPanel.setBackground(UiTheme.CARD);
        paymentPanel.setBorder(UiTheme.cardBorder());
        JLabel paymentTitle = new JLabel("Informasi Pembayaran");
        paymentTitle.setFont(new Font("Segoe UI", Font.BOLD, 14));
        paymentTitle.setForeground(TEXT);
        paymentPanel.add(paymentTitle, BorderLayout.NORTH);
        Object paymentValue = transaction.get("pembayaran");
        if (paymentValue instanceof Map<?, ?> payment) {
            JPanel paymentInfo = new JPanel(new GridLayout(0, 2, 12, 6));
            paymentInfo.setOpaque(false);
            addInfo(paymentInfo, "ID Pembayaran", payment.get("idPembayaran"));
            addInfo(paymentInfo, "Metode", payment.get("metode"));
            addInfo(paymentInfo, "Jumlah Bayar", formatMoney(payment.get("jumlahBayar")));
            addInfo(paymentInfo, "Tanggal Pembayaran", formatDate(payment.get("tanggalPembayaran")));
            paymentPanel.add(paymentInfo, BorderLayout.CENTER);
        } else {
            JLabel unavailable = new JLabel(paymentDisplay(transaction, null));
            unavailable.setForeground(MUTED);
            unavailable.setFont(new Font("Segoe UI", Font.PLAIN, 13));
            paymentPanel.add(unavailable, BorderLayout.CENTER);
        }

        content.add(info, BorderLayout.NORTH);
        content.add(detailScroll, BorderLayout.CENTER);
        content.add(paymentPanel, BorderLayout.SOUTH);
        JButton close = button("Tutup", Color.WHITE, TEXT);
        close.addActionListener(event -> dialog.dispose());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actions.add(close);
        JScrollPane contentScroll = new JScrollPane(content);
        contentScroll.setBorder(BorderFactory.createEmptyBorder());
        contentScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        contentScroll.getVerticalScrollBar().setUnitIncrement(18);
        contentScroll.setPreferredSize(new Dimension(680, 430));
        dialog.add(contentScroll, BorderLayout.CENTER);
        dialog.add(actions, BorderLayout.SOUTH);
        UiTheme.fitDialogToScreen(dialog, this);
        dialog.setVisible(true);
    }

    private void addInfo(JPanel panel, String label, Object value) {
        JLabel name = new JLabel(label);
        name.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        name.setForeground(MUTED);
        JLabel text = new JLabel(value == null ? "-" : value.toString());
        text.setFont(new Font("Segoe UI", Font.BOLD, 12));
        text.setForeground(TEXT);
        panel.add(name);
        panel.add(text);
    }

    private void styleDetailTable(JTable detailTable) {
        UiTheme.styleTable(detailTable);
    }

    private String formatMoney(Object value) {
        if (value == null) return "-";
        return currency.format(new BigDecimal(value.toString()));
    }

    private String formatDate(Object value) {
        if (value == null) return "-";
        try {
            return LocalDateTime.parse(value.toString(), inputDate).format(outputDate);
        } catch (DateTimeParseException ignored) {
            return value.toString();
        }
    }

    private static String displayStatus(Object status) {
        if (status == null) return "-";
        return switch (status.toString().toLowerCase(Locale.ROOT)) {
            case "selesai" -> "Lunas";
            case "menunggu_pembayaran" -> "Belum Dibayar";
            case "dibatalkan" -> "Dibatalkan";
            default -> status.toString();
        };
    }

    private static String paymentDisplay(Map<String, Object> transaction, Object method) {
        String status = value(transaction.get("status")).toLowerCase(Locale.ROOT);
        if ("menunggu_pembayaran".equals(status)) return "Belum Dibayar";
        if ("dibatalkan".equals(status)) return "Dibatalkan";
        if (method != null && !method.toString().isBlank()) return method.toString();
        if ("selesai".equals(status)) return "Metode tidak tersedia";
        return "-";
    }

    private void showApiError(String title, Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException)
                && cause.getCause() != null) cause = cause.getCause();
        String message = cause instanceof ApiClient.ApiException apiError
                ? "HTTP " + apiError.getStatusCode() + ": " + apiError.getMessage()
                : cause.getMessage() == null ? cause.toString() : cause.getMessage();
        showError(title + ": " + message);
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.ERROR_MESSAGE);
    }

    private void showError(String message) {
        setFeedback(message, UiTheme.DANGER);
    }

    private void setFeedback(String message, Color color) {
        feedback.setText(message);
        feedback.setForeground(color);
    }

    private String errorMessage(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException)
                && cause.getCause() != null) cause = cause.getCause();
        return cause instanceof ApiClient.ApiException apiError
                ? "HTTP " + apiError.getStatusCode() + ": " + apiError.getMessage()
                : cause.getMessage() == null ? cause.toString() : cause.getMessage();
    }
}
