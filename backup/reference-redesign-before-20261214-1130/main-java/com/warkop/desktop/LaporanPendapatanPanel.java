package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.SpinnerDateModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

/** Admin-only daily and monthly revenue reports loaded from the authenticated API. */
public final class LaporanPendapatanPanel extends JPanel {
    private static final String DAILY = "Harian";
    private static final String MONTHLY = "Bulanan";
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("id-ID"));
    private static final Locale INDONESIAN = Locale.forLanguageTag("id-ID");

    private final ApiClient apiClient;
    private final NumberFormat currency = NumberFormat.getCurrencyInstance(INDONESIAN);
    private final JComboBox<String> modeCombo = new JComboBox<>(new String[]{DAILY, MONTHLY});
    private final JSpinner dateSpinner = new JSpinner(new SpinnerDateModel());
    private final JComboBox<String> monthCombo = new JComboBox<>(new String[]{
        "Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus",
        "September", "Oktober", "November", "Desember"});
    private final JSpinner yearSpinner = new JSpinner(new SpinnerNumberModel(LocalDate.now().getYear(), 1900, 9999, 1));
    private final JButton loadButton = UiTheme.button("Tampilkan", UiTheme.PRIMARY, Color.WHITE);
    private final JLabel feedback = new JLabel("Pilih periode lalu tampilkan laporan.");
    private final JLabel revenueValue = metricValue();
    private final JLabel countValue = metricValue();
    private final JLabel cashValue = metricValue();
    private final JLabel qrisValue = metricValue();
    private final JLabel averageValue = metricValue();
    private final DefaultTableModel dailyModel = new DefaultTableModel(
            new Object[]{"Tanggal", "Jumlah Transaksi", "Total Pendapatan"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable dailyTable = new JTable(dailyModel);
    private final JPanel monthlyCard = new JPanel(new BorderLayout());
    private final DefaultTableModel detailModel = new DefaultTableModel(
            new Object[]{"ID Penjualan", "Tanggal dan Waktu Pembayaran", "Nama Kasir", "Nama Pesanan", "Metode Pembayaran", "Jumlah Pembayaran"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable detailTable = new JTable(detailModel);
    private final JLabel detailFeedback = new JLabel("Pilih periode lalu tampilkan rincian transaksi.");
    private final JPanel detailCard = new JPanel(new BorderLayout(0, 8));
    private final DefaultTableModel productModel = new DefaultTableModel(
            new Object[]{"ID Penjualan", "Nama Produk", "Jumlah Terjual", "Harga Satuan", "Subtotal"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable productTable = new JTable(productModel);
    private final JButton viewOrderButton = UiTheme.button("Lihat Pesanan", UiTheme.ACCENT_SOFT, UiTheme.TEXT);
    private final JLabel productFeedback = new JLabel("Pilih periode lalu tampilkan rincian produk.");
    private final JPanel productCard = new JPanel(new BorderLayout(0, 8));
    private final AtomicLong requestVersion = new AtomicLong();
    private int activeReportRequests;
    private boolean orderDetailInProgress;

    public LaporanPendapatanPanel(ApiClient apiClient) {
        this.apiClient = apiClient;
        if (!RoleAccess.canAccessSection(apiClient.sessionManager(), RoleAccess.REVENUE_REPORT)) {
            throw new SecurityException("Role Anda tidak diizinkan untuk membuka laporan pendapatan.");
        }
        currency.setMaximumFractionDigits(0);
        setLayout(new BorderLayout(0, 18));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        add(buildContent(), BorderLayout.CENTER);
        modeCombo.addActionListener(event -> periodChanged());
        dateSpinner.addChangeListener(event -> periodChanged());
        monthCombo.addActionListener(event -> periodChanged());
        yearSpinner.addChangeListener(event -> periodChanged());
        loadButton.addActionListener(event -> loadReport());
        viewOrderButton.addActionListener(event -> showSelectedOrder());
        productTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) viewOrderButton.setEnabled(!orderDetailInProgress
                    && productTable.getSelectedRow() >= 0);
        });
        viewOrderButton.setEnabled(false);
        updateModeControls();
        clearReport();
        loadReport();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(0, 14));
        header.setOpaque(false);
        JPanel titles = new JPanel(new BorderLayout(0, 5));
        titles.setOpaque(false);
        JLabel title = new JLabel("Laporan Pendapatan");
        UiTheme.stylePageTitle(title);
        JLabel subtitle = new JLabel("Pantau pendapatan berdasarkan tanggal pembayaran yang tercatat.");
        UiTheme.stylePageSubtitle(subtitle);
        titles.add(title, BorderLayout.NORTH);
        titles.add(subtitle, BorderLayout.CENTER);
        header.add(titles, BorderLayout.NORTH);

        JPanel controls = new JPanel(UiTheme.wrappingFlow(FlowLayout.LEFT, 8, 6));
        controls.setOpaque(false);
        JLabel modeLabel = new JLabel("Periode:");
        modeLabel.setForeground(UiTheme.TEXT);
        UiTheme.styleInput(modeCombo);
        UiTheme.styleInput(monthCombo);
        JSpinner.DateEditor editor = new JSpinner.DateEditor(dateSpinner, "dd MMM yyyy");
        dateSpinner.setEditor(editor);
        UiTheme.styleInput(editor.getTextField());
        UiTheme.styleInput(((JSpinner.DefaultEditor) yearSpinner.getEditor()).getTextField());
        controls.add(modeLabel);
        controls.add(modeCombo);
        controls.add(dateSpinner);
        controls.add(monthCombo);
        controls.add(yearSpinner);
        controls.add(loadButton);
        header.add(controls, BorderLayout.SOUTH);
        return header;
    }

    private JPanel buildContent() {
        JPanel content = new JPanel(new BorderLayout(0, 14));
        content.setOpaque(false);
        JPanel metrics = new JPanel(UiTheme.responsiveGrid(178, 10, 10, 5));
        metrics.setOpaque(false);
        metrics.add(metricCard("Total Pendapatan", revenueValue, true));
        metrics.add(metricCard("Jumlah Transaksi", countValue, false));
        metrics.add(metricCard("Total Tunai", cashValue, false));
        metrics.add(metricCard("Total QRIS", qrisValue, false));
        metrics.add(metricCard("Rata-rata Transaksi", averageValue, false));
        content.add(metrics, BorderLayout.NORTH);

        monthlyCard.setBackground(UiTheme.CARD);
        monthlyCard.setBorder(UiTheme.cardBorder());
        UiTheme.styleTable(dailyTable);
        JLabel recapTitle = new JLabel("Rekap Pendapatan Harian", SwingConstants.LEFT);
        recapTitle.setFont(new Font("Segoe UI", Font.BOLD, 14));
        recapTitle.setForeground(UiTheme.TEXT);
        monthlyCard.add(recapTitle, BorderLayout.NORTH);
        JScrollPane recapScroll = new JScrollPane(dailyTable);
        recapScroll.setPreferredSize(new java.awt.Dimension(1, 170));
        monthlyCard.add(recapScroll, BorderLayout.CENTER);
        monthlyCard.setVisible(false);

        detailCard.setBackground(UiTheme.CARD);
        detailCard.setBorder(UiTheme.cardBorder());
        JLabel detailTitle = new JLabel("Rincian Transaksi", SwingConstants.LEFT);
        UiTheme.styleSectionTitle(detailTitle);
        UiTheme.styleTable(detailTable);
        JScrollPane detailScroll = new JScrollPane(detailTable);
        detailScroll.setPreferredSize(new java.awt.Dimension(1, 210));
        detailCard.add(detailTitle, BorderLayout.NORTH);
        detailCard.add(detailScroll, BorderLayout.CENTER);
        detailFeedback.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        detailFeedback.setForeground(UiTheme.MUTED);
        detailCard.add(detailFeedback, BorderLayout.SOUTH);

        productCard.setBackground(UiTheme.CARD);
        productCard.setBorder(UiTheme.cardBorder());
        JPanel productHeading = new JPanel(new BorderLayout(8, 0));
        productHeading.setOpaque(false);
        JLabel productTitle = new JLabel("Rincian Produk Terjual");
        UiTheme.styleSectionTitle(productTitle);
        productHeading.add(productTitle, BorderLayout.WEST);
        productHeading.add(viewOrderButton, BorderLayout.EAST);
        UiTheme.styleTable(productTable);
        JScrollPane productScroll = new JScrollPane(productTable);
        productScroll.setPreferredSize(new java.awt.Dimension(1, 210));
        productCard.add(productHeading, BorderLayout.NORTH);
        productCard.add(productScroll, BorderLayout.CENTER);
        productFeedback.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        productFeedback.setForeground(UiTheme.MUTED);
        productCard.add(productFeedback, BorderLayout.SOUTH);

        JPanel sections = new JPanel();
        sections.setLayout(new javax.swing.BoxLayout(sections, javax.swing.BoxLayout.Y_AXIS));
        sections.setOpaque(false);
        sections.add(monthlyCard);
        sections.add(detailCard);
        sections.add(productCard);
        JScrollPane resultScroll = new JScrollPane(sections);
        resultScroll.setBorder(BorderFactory.createEmptyBorder());
        resultScroll.setOpaque(false);
        resultScroll.getViewport().setOpaque(false);
        resultScroll.getVerticalScrollBar().setUnitIncrement(18);
        content.add(resultScroll, BorderLayout.CENTER);
        feedback.setBorder(BorderFactory.createEmptyBorder(3, 2, 3, 2));
        feedback.setForeground(UiTheme.MUTED);
        feedback.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        content.add(feedback, BorderLayout.SOUTH);
        return content;
    }

    private JPanel metricCard(String title, JLabel value, boolean featured) {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setBackground(featured ? UiTheme.PRIMARY_SOFT : Color.WHITE);
        card.setBorder(UiTheme.cardBorder());
        JLabel label = new JLabel(title);
        label.setForeground(UiTheme.MUTED);
        label.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        if (featured) value.setForeground(UiTheme.PRIMARY);
        card.add(label, BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        return card;
    }

    private static JLabel metricValue() {
        JLabel value = new JLabel("—");
        value.setFont(new Font("Segoe UI", Font.BOLD, 17));
        value.setForeground(UiTheme.TEXT);
        return value;
    }

    private void periodChanged() {
        requestVersion.incrementAndGet();
        updateModeControls();
        clearReport();
        feedback.setText("Periode berubah. Tampilkan laporan untuk memuat data periode ini.");
        feedback.setForeground(UiTheme.MUTED);
        detailFeedback.setText("Periode berubah. Tampilkan laporan untuk memuat rincian transaksi.");
        detailFeedback.setForeground(UiTheme.MUTED);
        productFeedback.setText("Periode berubah. Tampilkan laporan untuk memuat rincian produk.");
        productFeedback.setForeground(UiTheme.MUTED);
    }

    private void updateModeControls() {
        boolean daily = DAILY.equals(modeCombo.getSelectedItem());
        dateSpinner.setVisible(daily);
        monthCombo.setVisible(!daily);
        yearSpinner.setVisible(!daily);
        monthlyCard.setVisible(!daily);
        revalidate();
        repaint();
    }

    private CompletableFuture<?> loadReport() {
        activeReportRequests++;
        long requestId = requestVersion.incrementAndGet();
        boolean daily = DAILY.equals(modeCombo.getSelectedItem());
        LocalDate requestedDate = daily ? selectedDate() : null;
        int requestedMonth = monthCombo.getSelectedIndex() + 1;
        int requestedYear = ((Number) yearSpinner.getValue()).intValue();
        clearReport();
        feedback.setText("Memuat laporan " + (daily ? "harian" : "bulanan") + "…");
        feedback.setForeground(UiTheme.MUTED);
        detailFeedback.setText("Memuat rincian transaksi…");
        detailFeedback.setForeground(UiTheme.MUTED);
        productFeedback.setText("Memuat rincian produk…");
        productFeedback.setForeground(UiTheme.MUTED);

        var call = daily
                ? apiClient.getLaporanPendapatanHarian(requestedDate)
                : apiClient.getLaporanPendapatanBulanan(requestedMonth, requestedYear);
        LocalDate periodStart = daily ? requestedDate : LocalDate.of(requestedYear, requestedMonth, 1);
        LocalDate periodEndExclusive = daily ? periodStart.plusDays(1) : periodStart.plusMonths(1);
        CompletableFuture<Void> reportUi = new CompletableFuture<>();
        call.whenComplete((report, error) -> SwingUtilities.invokeLater(() -> {
            if (requestVersion.get() != requestId) reportUi.complete(null);
            else if (error != null) {
                showLoadError(error);
                reportUi.completeExceptionally(error);
            } else {
                displayReport(report, daily);
                reportUi.complete(null);
            }
        }));
        CompletableFuture<Void> detailUi = new CompletableFuture<>();
        apiClient.getRiwayatPenjualan().whenComplete((transactions, error) -> {
            if (error != null) {
                SwingUtilities.invokeLater(() -> {
                    if (requestVersion.get() == requestId) showDetailError(error);
                    if (requestVersion.get() == requestId) detailUi.completeExceptionally(error);
                    else detailUi.complete(null);
                });
                return;
            }
            java.util.concurrent.CompletableFuture.supplyAsync(() -> new PeriodDetails(
                    transactionsForPeriod(transactions, periodStart, periodEndExclusive),
                    productsForPeriod(transactions, periodStart, periodEndExclusive)))
                    .whenComplete((rows, filterError) -> SwingUtilities.invokeLater(() -> {
                        if (requestVersion.get() != requestId) detailUi.complete(null);
                        else if (filterError != null) {
                            showDetailError(filterError);
                            detailUi.completeExceptionally(filterError);
                        } else {
                            displayDetails(rows.payments());
                            displayProductDetails(rows.products());
                            detailUi.complete(null);
                        }
                    }));
        });
        return CompletableFuture.allOf(reportUi, detailUi).whenComplete((ignored, error) ->
                SwingUtilities.invokeLater(() -> {
                    activeReportRequests = Math.max(0, activeReportRequests - 1);
                }));
    }

    boolean canAutoRefresh() { return activeReportRequests == 0 && !orderDetailInProgress; }

    CompletableFuture<?> refreshAutomatically() {
        return canAutoRefresh() ? loadReport() : CompletableFuture.completedFuture(null);
    }

    private LocalDate selectedDate() {
        return ((java.util.Date) dateSpinner.getValue()).toInstant()
                .atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private void displayReport(LaporanPendapatanResponse report, boolean daily) {
        revenueValue.setText(formatMoney(report.totalPendapatan()));
        countValue.setText(Long.toString(report.jumlahTransaksi()));
        cashValue.setText(formatMoney(report.totalTunai()));
        qrisValue.setText(formatMoney(report.totalQris()));
        averageValue.setText(formatMoney(report.rataRataTransaksi()));
        dailyModel.setRowCount(0);
        List<RekapPendapatanHarianResponse> recap = report.rekapHarian();
        if (!daily && recap != null) {
            for (RekapPendapatanHarianResponse item : recap) {
                dailyModel.addRow(new Object[]{formatDate(item.tanggal()), item.jumlahTransaksi(), formatMoney(item.totalPendapatan())});
            }
        }
        if (report.jumlahTransaksi() == 0) {
            feedback.setText(daily ? "Tidak ada transaksi pada tanggal ini." : "Tidak ada transaksi pada bulan ini.");
            feedback.setForeground(UiTheme.MUTED);
        } else {
            feedback.setText("Laporan berhasil dimuat dari API.");
            feedback.setForeground(UiTheme.SUCCESS);
        }
    }

    private void clearReport() {
        revenueValue.setText(formatMoney(BigDecimal.ZERO));
        countValue.setText("0");
        cashValue.setText(formatMoney(BigDecimal.ZERO));
        qrisValue.setText(formatMoney(BigDecimal.ZERO));
        averageValue.setText(formatMoney(BigDecimal.ZERO));
        dailyModel.setRowCount(0);
        detailModel.setRowCount(0);
        productModel.setRowCount(0);
        viewOrderButton.setEnabled(false);
    }

    static List<PaymentDetail> transactionsForPeriod(List<Map<String, Object>> transactions,
            LocalDate startInclusive, LocalDate endExclusive) {
        List<PaymentDetail> rows = new ArrayList<>();
        for (Map<String, Object> transaction : transactions) {
            if (!"selesai".equalsIgnoreCase(String.valueOf(transaction.get("status")))) continue;
            if (!(transaction.get("pembayaran") instanceof Map<?, ?> payment)) continue;
            LocalDateTime paidAt = parsePaymentDate(payment.get("tanggalPembayaran"));
            if (paidAt == null) continue;
            LocalDate paidDate = paidAt.toLocalDate();
            if (paidDate.isBefore(startInclusive) || !paidDate.isBefore(endExclusive)) continue;
            rows.add(new PaymentDetail(transaction.get("idPenjualan"), paidAt,
                    transaction.get("namaPegawai"), OrderNames.fromSale(transaction),
                    payment.get("metode"), payment.get("jumlahBayar")));
        }
        rows.sort(Comparator.comparing(PaymentDetail::paidAt).reversed());
        return List.copyOf(rows);
    }

    static List<ProductDetail> productsForPeriod(List<Map<String, Object>> transactions,
            LocalDate startInclusive, LocalDate endExclusive) {
        List<ProductDetail> rows = new ArrayList<>();
        for (Map<String, Object> transaction : transactions) {
            if (!"selesai".equalsIgnoreCase(String.valueOf(transaction.get("status")))) continue;
            if (!(transaction.get("pembayaran") instanceof Map<?, ?> payment)) continue;
            LocalDateTime paidAt = parsePaymentDate(payment.get("tanggalPembayaran"));
            if (paidAt == null || paidAt.toLocalDate().isBefore(startInclusive)
                    || !paidAt.toLocalDate().isBefore(endExclusive)) continue;
            if (!(transaction.get("detail") instanceof List<?> details)) continue;
            for (Object detail : details) {
                if (!(detail instanceof Map<?, ?> item)) continue;
                rows.add(new ProductDetail(transaction.get("idPenjualan"), item.get("namaProduk"),
                        item.get("kuantitas"), item.get("hargaSatuan"), item.get("subtotal")));
            }
        }
        rows.sort(Comparator.comparingLong(LaporanPendapatanPanel::saleId).reversed());
        return List.copyOf(rows);
    }

    private static long saleId(ProductDetail detail) {
        return detail.idPenjualan() instanceof Number number ? number.longValue() : Long.MIN_VALUE;
    }

    private static LocalDateTime parsePaymentDate(Object value) {
        if (value == null) return null;
        try {
            return LocalDateTime.parse(value.toString(), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (DateTimeParseException localFailure) {
            try {
                return java.time.OffsetDateTime.parse(value.toString(), DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                        .atZoneSameInstant(ZoneId.of("Asia/Jakarta")).toLocalDateTime();
            } catch (DateTimeParseException invalidDate) {
                return null;
            }
        }
    }

    private void displayDetails(List<PaymentDetail> rows) {
        detailModel.setRowCount(0);
        for (PaymentDetail row : rows) {
            detailModel.addRow(new Object[]{row.idPenjualan(), formatDateTime(row.paidAt()),
                row.namaPegawai() == null ? "-" : row.namaPegawai(),
                row.namaPesanan(),
                row.metode() == null ? "-" : row.metode(), formatMoneyValue(row.jumlahBayar())});
        }
        if (rows.isEmpty()) {
            detailFeedback.setText("Tidak ada transaksi lunas pada periode ini.");
            detailFeedback.setForeground(UiTheme.MUTED);
        } else {
            detailFeedback.setText(rows.size() + " transaksi lunas ditampilkan.");
            detailFeedback.setForeground(UiTheme.SUCCESS);
        }
    }

    private void displayProductDetails(List<ProductDetail> rows) {
        productModel.setRowCount(0);
        for (ProductDetail row : rows) {
            productModel.addRow(new Object[]{row.idPenjualan(), row.namaProduk() == null ? "-" : row.namaProduk(),
                row.jumlah() == null ? "-" : row.jumlah(), formatMoneyValue(row.hargaSatuan()),
                formatMoneyValue(row.subtotal())});
        }
        if (rows.isEmpty()) {
            productFeedback.setText("Tidak ada rincian produk dari transaksi lunas pada periode ini.");
            productFeedback.setForeground(UiTheme.MUTED);
        } else {
            productFeedback.setText(rows.size() + " baris produk dari transaksi lunas ditampilkan.");
            productFeedback.setForeground(UiTheme.SUCCESS);
        }
        viewOrderButton.setEnabled(!orderDetailInProgress && productTable.getSelectedRow() >= 0);
    }

    private void showSelectedOrder() {
        int selected = productTable.getSelectedRow();
        if (selected < 0 || orderDetailInProgress) return;
        int modelRow = productTable.convertRowIndexToModel(selected);
        Object value = productModel.getValueAt(modelRow, 0);
        if (!(value instanceof Number id)) {
            productFeedback.setText("ID penjualan dari API tidak valid.");
            productFeedback.setForeground(UiTheme.DANGER);
            return;
        }
        orderDetailInProgress = true;
        long requestedPeriodVersion = requestVersion.get();
        viewOrderButton.setEnabled(false);
        productFeedback.setText("Memuat detail pesanan #" + id + "…");
        productFeedback.setForeground(UiTheme.MUTED);
        apiClient.getPenjualan(id.longValue()).whenComplete((sale, error) -> SwingUtilities.invokeLater(() -> {
            orderDetailInProgress = false;
            Object currentId = selectedProductSaleId();
            viewOrderButton.setEnabled(currentId != null);
            if (requestVersion.get() != requestedPeriodVersion
                    || !(currentId instanceof Number currentNumber)
                    || currentNumber.longValue() != id.longValue()) {
                return;
            }
            if (error != null) showDetailError(error);
            else {
                productFeedback.setText("Detail pesanan #" + id + " berhasil dimuat.");
                productFeedback.setForeground(UiTheme.SUCCESS);
                DetailPesananDialog.show(this, sale);
            }
        }));
    }

    private Object selectedProductSaleId() {
        int row = productTable.getSelectedRow();
        if (row < 0) return null;
        return productModel.getValueAt(productTable.convertRowIndexToModel(row), 0);
    }

    private String formatDateTime(LocalDateTime dateTime) {
        return dateTime == null ? "-" : DateTimeFormatter.ofPattern(
                "dd MMM yyyy, HH:mm", INDONESIAN).format(dateTime);
    }

    private String formatMoneyValue(Object value) {
        return value == null ? "-" : formatMoney(new BigDecimal(value.toString()));
    }

    private void showDetailError(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException)
                && cause.getCause() != null) cause = cause.getCause();
        if (cause instanceof ApiClient.ApiException apiError && apiError.getStatusCode() == 403) {
            detailFeedback.setText("Akses ditolak (HTTP 403) saat memuat rincian transaksi.");
        } else if (cause instanceof ApiClient.ApiException apiError) {
            detailFeedback.setText("Rincian transaksi gagal dimuat (HTTP " + apiError.getStatusCode()
                    + "): " + apiError.getMessage());
        } else {
            detailFeedback.setText("Rincian transaksi gagal dimuat: "
                    + (cause.getMessage() == null ? cause.toString() : cause.getMessage()));
        }
        detailModel.setRowCount(0);
        detailFeedback.setForeground(UiTheme.DANGER);
        productModel.setRowCount(0);
        productFeedback.setText("Rincian produk tidak tersedia karena data transaksi gagal dimuat.");
        productFeedback.setForeground(UiTheme.DANGER);
        viewOrderButton.setEnabled(false);
    }

    record PaymentDetail(Object idPenjualan, LocalDateTime paidAt, Object namaPegawai,
            String namaPesanan, Object metode, Object jumlahBayar) { }

    record ProductDetail(Object idPenjualan, Object namaProduk, Object jumlah,
            Object hargaSatuan, Object subtotal) { }

    private record PeriodDetails(List<PaymentDetail> payments, List<ProductDetail> products) { }

    private void showLoadError(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException)
                && cause.getCause() != null) cause = cause.getCause();
        String message;
        if (cause instanceof ApiClient.ApiException apiError && apiError.getStatusCode() == 403) {
            message = "Akses ditolak (HTTP 403). Laporan hanya tersedia untuk Admin.";
        } else if (cause instanceof ApiClient.ApiException apiError && apiError.getStatusCode() == 401) {
            message = "Sesi login berakhir (HTTP 401). Silakan login kembali.";
        } else if (cause instanceof ApiClient.ApiException apiError) {
            message = "Gagal memuat laporan (HTTP " + apiError.getStatusCode() + "): " + apiError.getMessage();
        } else {
            message = "Gagal memuat laporan: " + (cause.getMessage() == null ? cause.toString() : cause.getMessage());
        }
        feedback.setText(message);
        feedback.setForeground(UiTheme.DANGER);
    }

    private String formatMoney(BigDecimal amount) {
        return currency.format(amount == null ? BigDecimal.ZERO : amount);
    }

    private String formatDate(LocalDate date) {
        return date == null ? "-" : DAY_FORMAT.format(date);
    }
}
