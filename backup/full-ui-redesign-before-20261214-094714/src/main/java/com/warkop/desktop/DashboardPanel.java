package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager2;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicLong;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public class DashboardPanel extends JPanel {

    private static final Color TEXT = UiTheme.TEXT;
    private static final Color MUTED = UiTheme.MUTED;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Jakarta");
    private static final Locale INDONESIAN = Locale.forLanguageTag("id-ID");
    private final ApiClient apiClient;
    private final NumberFormat currency = NumberFormat.getCurrencyInstance(INDONESIAN);
    private final DateTimeFormatter inputDate = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private final DateTimeFormatter outputDate = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", INDONESIAN);
    private final DateTimeFormatter chartDate = DateTimeFormatter.ofPattern("dd MMM", INDONESIAN);
    private final JLabel productsValue = valueLabel();
    private final JLabel categoriesValue = valueLabel();
    private final JLabel employeesValue = valueLabel();
    private final JLabel salesValue = valueLabel();
    private final JLabel revenueValue = valueLabel();
    private final JLabel todayRevenueValue = valueLabel();
    private final JLabel todayTransactionsValue = valueLabel();
    private final JLabel feedback = new JLabel(" ");
    private final JLabel chartFeedback = new JLabel("Grafik akan dimuat dari API.");
    private final JButton refreshButton = UiTheme.button("Refresh", Color.WHITE, TEXT);
    private final JButton recentDetailButton = UiTheme.button("Lihat Pesanan", UiTheme.ACCENT_SOFT, TEXT);
    private final RevenueChart revenueChart = new RevenueChart();
    private final DefaultTableModel recentModel = new DefaultTableModel(
            new Object[]{"ID Penjualan", "Tanggal", "Nama Pegawai", "Nama Pesanan", "Total"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable recentTable = new JTable(recentModel);
    private final AtomicLong refreshVersion = new AtomicLong();
    private boolean refreshInProgress;
    private boolean recentDetailInProgress;
    private CompletableFuture<Void> refreshCompletion;

    public DashboardPanel(ApiClient apiClient) {
        this.apiClient = apiClient;
        currency.setMaximumFractionDigits(0);
        setLayout(new BorderLayout(0, 20));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        JScrollPane bodyScroll = new JScrollPane(buildBody());
        bodyScroll.setBorder(BorderFactory.createEmptyBorder());
        bodyScroll.setOpaque(false);
        bodyScroll.getViewport().setOpaque(false);
        bodyScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        bodyScroll.getVerticalScrollBar().setUnitIncrement(20);
        bodyScroll.getHorizontalScrollBar().setUnitIncrement(20);
        add(bodyScroll, BorderLayout.CENTER);
        refreshButton.addActionListener(event -> refresh());
        recentDetailButton.addActionListener(event -> showSelectedRecentOrder());
        recentDetailButton.setEnabled(false);
        recentTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                recentDetailButton.setEnabled(!recentDetailInProgress && recentTable.getSelectedRow() >= 0);
            }
        });
        refresh();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(0, 6));
        header.setOpaque(false);
        JPanel titleGroup = new JPanel(new BorderLayout(0, 6));
        titleGroup.setOpaque(false);
        JLabel title = new JLabel("Dashboard");
        UiTheme.stylePageTitle(title);
        JLabel subtitle = new JLabel("Ringkasan aktual operasional warkop Anda.");
        UiTheme.stylePageSubtitle(subtitle);
        titleGroup.add(title, BorderLayout.NORTH);
        titleGroup.add(subtitle, BorderLayout.CENTER);
        header.add(titleGroup, BorderLayout.WEST);
        header.add(refreshButton, BorderLayout.EAST);
        return header;
    }

    private JPanel buildBody() {
        JPanel body = UiTheme.responsiveScrollablePanel(new BorderLayout(0, 18));
        body.setOpaque(false);
        JPanel cards = new JPanel(new ResponsiveCardLayout(12, 12, 260, 154));
        cards.setOpaque(false);
        cards.add(summaryCard(new StatIcon(StatIcon.Kind.PRODUCT, UiTheme.PRIMARY), "Total Produk", productsValue, false));
        cards.add(summaryCard(new StatIcon(StatIcon.Kind.CATEGORY, UiTheme.COFFEE), "Total Kategori", categoriesValue, false));
        cards.add(summaryCard(new StatIcon(StatIcon.Kind.EMPLOYEE, UiTheme.SUCCESS), "Pegawai Aktif", employeesValue, false));
        cards.add(summaryCard(new StatIcon(StatIcon.Kind.TRANSACTION, UiTheme.PRIMARY_HOVER), "Total Transaksi", salesValue, false));
        cards.add(summaryCard(textStatIcon("Rp", UiTheme.COFFEE), "Total Pendapatan", revenueValue, true));
        cards.add(summaryCard(textStatIcon("Rp", UiTheme.SUCCESS), "Pendapatan Hari Ini", todayRevenueValue, false));
        cards.add(summaryCard(new StatIcon(StatIcon.Kind.TRANSACTION, UiTheme.COFFEE), "Transaksi Hari Ini", todayTransactionsValue, false));
        cards.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent event) {
                cards.revalidate();
                if (cards.getParent() != null) cards.getParent().revalidate();
            }
        });

        JPanel recentCard = new JPanel(new BorderLayout(0, 12));
        recentCard.setBackground(UiTheme.CARD);
        recentCard.setBorder(UiTheme.cardBorder());
        JLabel recentTitle = new JLabel("Transaksi Terbaru");
        recentTitle.setFont(new Font("Segoe UI", Font.BOLD, 16));
        recentTitle.setForeground(TEXT);
        recentCard.add(recentTitle, BorderLayout.NORTH);
        styleTable(recentTable);
        JScrollPane scroll = new JScrollPane(recentTable);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        scroll.setPreferredSize(new Dimension(1, 210));
        recentCard.add(scroll, BorderLayout.CENTER);
        JPanel tableFooter = new JPanel(new BorderLayout());
        tableFooter.setOpaque(false);
        UiTheme.styleFeedback(feedback);
        tableFooter.add(feedback, BorderLayout.WEST);
        tableFooter.add(recentDetailButton, BorderLayout.EAST);
        recentCard.add(tableFooter, BorderLayout.SOUTH);

        JPanel stack = new JPanel(new BorderLayout(0, 18));
        stack.setOpaque(false);
        stack.add(cards, BorderLayout.NORTH);
        JPanel reports = new JPanel(new BorderLayout(0, 18));
        reports.setOpaque(false);
        reports.add(buildRevenueCard(), BorderLayout.NORTH);
        reports.add(recentCard, BorderLayout.CENTER);
        stack.add(reports, BorderLayout.CENTER);
        body.add(stack, BorderLayout.CENTER);
        return body;
    }

    private JPanel buildRevenueCard() {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setBackground(UiTheme.CARD);
        card.setBorder(UiTheme.cardBorder());
        JPanel heading = new JPanel(new BorderLayout(0, 5));
        heading.setOpaque(false);
        JLabel title = new JLabel("Pendapatan 7 Hari Terakhir");
        UiTheme.styleSectionTitle(title);
        chartFeedback.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        chartFeedback.setForeground(MUTED);
        heading.add(title, BorderLayout.NORTH);
        heading.add(chartFeedback, BorderLayout.SOUTH);
        revenueChart.setPreferredSize(new Dimension(1, 220));
        revenueChart.setMinimumSize(new Dimension(0, 180));
        card.add(heading, BorderLayout.NORTH);
        card.add(revenueChart, BorderLayout.CENTER);
        return card;
    }

    private JPanel summaryCard(JComponent icon, String title, JLabel value, boolean featured) {
        JPanel card = new JPanel(new BorderLayout(0, 13));
        card.setBackground(UiTheme.CARD);
        card.setBorder(UiTheme.cardBorder());
        if (featured) {
            card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(UiTheme.COFFEE, 2),
                    BorderFactory.createEmptyBorder(16, 18, 15, 18)));
            value.setFont(new Font("Segoe UI", Font.BOLD, 25));
            value.setForeground(UiTheme.PRIMARY);
        }
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        titleLabel.setForeground(MUTED);
        JPanel copy = new JPanel(new BorderLayout(0, 4));
        copy.setOpaque(false);
        copy.add(value, BorderLayout.NORTH);
        copy.add(titleLabel, BorderLayout.CENTER);
        card.add(icon, BorderLayout.NORTH);
        card.add(copy, BorderLayout.CENTER);
        return card;
    }

    private JComponent textStatIcon(String text, Color accent) {
        JLabel icon = new JLabel(text, SwingConstants.CENTER);
        icon.setOpaque(true);
        icon.setBackground(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 28));
        icon.setForeground(accent);
        icon.setFont(new Font("Segoe UI", Font.BOLD, 18));
        icon.setPreferredSize(new Dimension(38, 38));
        return icon;
    }

    private static final class StatIcon extends JComponent {
        private enum Kind { PRODUCT, CATEGORY, EMPLOYEE, TRANSACTION }

        private final Kind kind;

        private StatIcon(Kind kind, Color accent) {
            this.kind = kind;
            setOpaque(true);
            setBackground(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 28));
            setForeground(accent);
            setPreferredSize(new Dimension(38, 38));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(getForeground());
                g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                double x = (getWidth() - 24) / 2.0;
                double y = (getHeight() - 24) / 2.0;
                g.translate(x, y);
                switch (kind) {
                    case PRODUCT -> paintProduct(g);
                    case CATEGORY -> paintCategory(g);
                    case EMPLOYEE -> paintEmployee(g);
                    case TRANSACTION -> paintTransaction(g);
                }
            } finally {
                g.dispose();
            }
        }

        private void paintProduct(Graphics2D g) {
            Path2D box = new Path2D.Double();
            box.moveTo(12, 2.5);
            box.lineTo(22, 7.5);
            box.lineTo(22, 18.5);
            box.lineTo(12, 23.5);
            box.lineTo(2, 18.5);
            box.lineTo(2, 7.5);
            box.closePath();
            g.draw(box);
            g.draw(new Line2D.Double(2, 7.5, 12, 13));
            g.draw(new Line2D.Double(22, 7.5, 12, 13));
            g.draw(new Line2D.Double(12, 13, 12, 23.5));
        }

        private void paintCategory(Graphics2D g) {
            Path2D tag = new Path2D.Double();
            tag.moveTo(3, 4);
            tag.lineTo(14, 4);
            tag.lineTo(22, 12);
            tag.lineTo(12, 22);
            tag.lineTo(3, 13);
            tag.closePath();
            g.draw(tag);
            g.draw(new Ellipse2D.Double(7, 7, 3, 3));
        }

        private void paintEmployee(Graphics2D g) {
            g.draw(new Ellipse2D.Double(8.5, 2.5, 7, 7));
            Path2D shoulders = new Path2D.Double();
            shoulders.moveTo(3, 22);
            shoulders.curveTo(3.5, 16, 7, 12.5, 12, 12.5);
            shoulders.curveTo(17, 12.5, 20.5, 16, 21, 22);
            shoulders.closePath();
            g.draw(shoulders);
        }

        private void paintTransaction(Graphics2D g) {
            Shape receipt = new RoundRectangle2D.Double(5, 2, 14, 20, 2, 2);
            g.draw(receipt);
            g.draw(new Line2D.Double(8, 7, 16, 7));
            g.draw(new Line2D.Double(8, 11, 16, 11));
            g.draw(new Line2D.Double(8, 15, 14, 15));
        }
    }

    private JLabel valueLabel() {
        JLabel label = new JLabel("–");
        label.setFont(new Font("Segoe UI", Font.BOLD, 21));
        label.setForeground(TEXT);
        return label;
    }

    private void styleTable(JTable table) {
        UiTheme.styleTable(table);
    }

    private CompletableFuture<Void> refresh() {
        if (refreshInProgress) return refreshCompletion;
        refreshInProgress = true;
        refreshCompletion = new CompletableFuture<>();
        CompletableFuture<Void> completion = refreshCompletion;
        Object selectedRecentId = selectedRecentId();
        long requestId = refreshVersion.incrementAndGet();
        refreshButton.setEnabled(false);
        productsValue.setText("…");
        categoriesValue.setText("…");
        employeesValue.setText("…");
        salesValue.setText("…");
        revenueValue.setText("…");
        todayRevenueValue.setText("…");
        todayTransactionsValue.setText("…");
        recentModel.setRowCount(0);
        revenueChart.clear();
        chartFeedback.setText("Memuat grafik pendapatan…");
        chartFeedback.setForeground(MUTED);
        setFeedback("Memuat ringkasan dashboard…", MUTED);
        CompletableFuture<Map<String, Object>> summaryRequest = apiClient.getDashboardSummary();
        CompletableFuture<List<Map<String, Object>>> transactionsRequest = apiClient.getRiwayatPenjualan();
        CompletableFuture.allOf(summaryRequest, transactionsRequest).whenComplete((ignored, ignoredError) ->
                SwingUtilities.invokeLater(() -> {
                    if (refreshVersion.get() != requestId) {
                        refreshInProgress = false;
                        completion.complete(null);
                        return;
                    }
                    refreshButton.setEnabled(true);
                    Throwable summaryError = failureOf(summaryRequest);
                    Throwable transactionsError = failureOf(transactionsRequest);
                    if (summaryError == null) {
                        Map<String, Object> summary = summaryRequest.join();
                        productsValue.setText(valueOrZero(summary.get("totalProduk")));
                        categoriesValue.setText(valueOrZero(summary.get("totalKategori")));
                        employeesValue.setText(valueOrZero(summary.get("totalPegawaiAktif")));
                        salesValue.setText(valueOrZero(summary.get("totalTransaksi")));
                        revenueValue.setText(currency.format(decimal(summary.get("totalPendapatan"))));
                        renderRecent(transactionsError == null ? transactionsRequest.join() : List.of(), selectedRecentId);
                    } else {
                        setSummaryUnavailable();
                    }
                    if (transactionsError == null) {
                        RevenueData data;
                        try {
                            data = calculateRevenueData(transactionsRequest.join(), LocalDate.now(BUSINESS_ZONE));
                            todayRevenueValue.setText(currency.format(data.todayRevenue()));
                            todayTransactionsValue.setText(Long.toString(data.todayTransactionCount()));
                            revenueChart.setData(data);
                            if (data.hasTransactions()) {
                                chartFeedback.setText("Pendapatan lunas berdasarkan tanggal pembayaran.");
                                chartFeedback.setForeground(MUTED);
                            } else {
                                chartFeedback.setText("Belum ada transaksi lunas dalam 7 hari terakhir.");
                                chartFeedback.setForeground(MUTED);
                            }
                        } catch (RuntimeException invalidData) {
                            showChartError(invalidData);
                        }
                    } else {
                        showChartError(transactionsError);
                    }
                    if (summaryError != null) {
                        setFeedback("Gagal memuat ringkasan dashboard: " + errorMessage(summaryError), UiTheme.DANGER);
                    } else if (transactionsError != null) {
                        setFeedback("Ringkasan dimuat, tetapi data grafik gagal diambil.", UiTheme.DANGER);
                    } else {
                        setFeedback("Dashboard diperbarui dari API.", UiTheme.SUCCESS);
                    }
                    refreshInProgress = false;
                    if (summaryError != null) completion.completeExceptionally(summaryError);
                    else if (transactionsError != null) completion.completeExceptionally(transactionsError);
                    else completion.complete(null);
                }));
        return completion;
    }

    boolean canAutoRefresh() { return !refreshInProgress && !recentDetailInProgress; }

    CompletableFuture<?> refreshAutomatically() {
        return canAutoRefresh() ? refresh() : CompletableFuture.completedFuture(null);
    }

    private Object selectedRecentId() {
        int selected = recentTable.getSelectedRow();
        return selected < 0 ? null : recentModel.getValueAt(selected, 0);
    }

    private void setSummaryUnavailable() {
        productsValue.setText("—");
        categoriesValue.setText("—");
        employeesValue.setText("—");
        salesValue.setText("—");
        revenueValue.setText("—");
        recentModel.setRowCount(0);
    }

    private void showChartError(Throwable error) {
        todayRevenueValue.setText("—");
        todayTransactionsValue.setText("—");
        revenueChart.clear();
        chartFeedback.setText("Grafik gagal dimuat: " + errorMessage(error));
        chartFeedback.setForeground(UiTheme.DANGER);
    }

    private Throwable failureOf(CompletableFuture<?> request) {
        if (!request.isCompletedExceptionally()) return null;
        try {
            request.join();
            return null;
        } catch (CompletionException error) {
            return error;
        }
    }

    static RevenueData calculateRevenueData(List<Map<String, Object>> transactions, LocalDate today) {
        LocalDate firstDay = today.minusDays(6);
        java.util.LinkedHashMap<LocalDate, BigDecimal> daily = new java.util.LinkedHashMap<>();
        for (int offset = 0; offset < 7; offset++) daily.put(firstDay.plusDays(offset), BigDecimal.ZERO);
        long todayCount = 0;
        BigDecimal todayRevenue = BigDecimal.ZERO;
        boolean hasTransactions = false;
        Set<Object> seenSales = new HashSet<>();
        for (Map<String, Object> sale : transactions) {
            if (!"selesai".equalsIgnoreCase(String.valueOf(sale.get("status")))) continue;
            Object saleId = sale.get("idPenjualan");
            if (saleId != null && !seenSales.add(saleId)) continue;
            if (!(sale.get("pembayaran") instanceof Map<?, ?> payment)) continue;
            LocalDate paymentDate = paymentDate(payment.get("tanggalPembayaran"));
            if (paymentDate == null || !daily.containsKey(paymentDate)) continue;
            BigDecimal amount = decimal(payment.get("jumlahBayar"));
            daily.merge(paymentDate, amount, BigDecimal::add);
            hasTransactions = true;
            if (today.equals(paymentDate)) {
                todayCount++;
                todayRevenue = todayRevenue.add(amount);
            }
        }
        List<DailyRevenuePoint> points = daily.entrySet().stream()
                .map(entry -> new DailyRevenuePoint(entry.getKey(), entry.getValue()))
                .toList();
        return new RevenueData(List.copyOf(points), todayRevenue, todayCount, hasTransactions);
    }

    private static LocalDate paymentDate(Object value) {
        if (value == null) return null;
        String text = value.toString();
        try {
            return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .atZone(BUSINESS_ZONE).toLocalDate();
        } catch (DateTimeParseException localDateTimeFailure) {
            try {
                return OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                        .atZoneSameInstant(BUSINESS_ZONE).toLocalDate();
            } catch (DateTimeParseException invalidDate) {
                throw new IllegalArgumentException("Tanggal pembayaran dari API tidak valid: " + text,
                        invalidDate);
            }
        }
    }

    record DailyRevenuePoint(LocalDate date, BigDecimal amount) { }
    record RevenueData(List<DailyRevenuePoint> points, BigDecimal todayRevenue,
            long todayTransactionCount, boolean hasTransactions) { }

    private static final class RevenueChart extends JPanel {
        private static final int LEFT = 88;
        private static final int RIGHT = 18;
        private static final int TOP = 16;
        private static final int BOTTOM = 38;
        private static final NumberFormat axisNumber = NumberFormat.getIntegerInstance(INDONESIAN);
        private static final DateTimeFormatter axisDate = DateTimeFormatter.ofPattern("dd MMM", INDONESIAN);
        private RevenueData data;

        private RevenueChart() {
            setOpaque(true);
            setBackground(UiTheme.CARD);
            setMinimumSize(new Dimension(320, 160));
        }

        private void setData(RevenueData data) {
            this.data = data;
            repaint();
        }

        private void clear() {
            data = null;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (data == null || getWidth() <= LEFT + RIGHT || getHeight() <= TOP + BOTTOM) return;
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int plotWidth = getWidth() - LEFT - RIGHT;
                int plotHeight = getHeight() - TOP - BOTTOM;
                BigDecimal max = data.points().stream().map(DailyRevenuePoint::amount)
                        .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
                if (max.compareTo(BigDecimal.ZERO) <= 0) max = BigDecimal.ONE;
                BigDecimal tick = max.divide(BigDecimal.valueOf(4), 2, java.math.RoundingMode.CEILING);
                BigDecimal axisMax = tick.multiply(BigDecimal.valueOf(4));
                g.setFont(new Font("Segoe UI", Font.PLAIN, 11));
                for (int i = 0; i <= 4; i++) {
                    int y = TOP + plotHeight - (plotHeight * i / 4);
                    BigDecimal labelValue = tick.multiply(BigDecimal.valueOf(i));
                    g.setColor(UiTheme.BORDER);
                    g.setStroke(new BasicStroke(1f));
                    g.drawLine(LEFT, y, LEFT + plotWidth, y);
                    g.setColor(MUTED);
                    String label = "Rp" + axisNumber.format(labelValue);
                    g.drawString(label, Math.max(2, LEFT - g.getFontMetrics().stringWidth(label) - 8), y + 4);
                }
                Path2D line = new Path2D.Double();
                List<DailyRevenuePoint> points = data.points();
                for (int i = 0; i < points.size(); i++) {
                    DailyRevenuePoint point = points.get(i);
                    double x = LEFT + (points.size() == 1 ? plotWidth / 2.0 : plotWidth * i / (points.size() - 1.0));
                    double ratio = point.amount().doubleValue() / axisMax.doubleValue();
                    double y = TOP + plotHeight - Math.max(0, Math.min(1, ratio)) * plotHeight;
                    if (i == 0) line.moveTo(x, y); else line.lineTo(x, y);
                    g.setColor(MUTED);
                    String label = axisDate.format(point.date());
                    int labelX = (int) Math.round(x - g.getFontMetrics().stringWidth(label) / 2.0);
                    g.drawString(label, labelX, TOP + plotHeight + 22);
                }
                g.setColor(UiTheme.COFFEE);
                g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(line);
                for (int i = 0; i < points.size(); i++) {
                    DailyRevenuePoint point = points.get(i);
                    double x = LEFT + (points.size() == 1 ? plotWidth / 2.0 : plotWidth * i / (points.size() - 1.0));
                    double ratio = point.amount().doubleValue() / axisMax.doubleValue();
                    double y = TOP + plotHeight - Math.max(0, Math.min(1, ratio)) * plotHeight;
                    g.setColor(Color.WHITE);
                    g.fill(new Ellipse2D.Double(x - 4, y - 4, 8, 8));
                    g.setColor(UiTheme.COFFEE);
                    g.draw(new Ellipse2D.Double(x - 4, y - 4, 8, 8));
                }
            } finally {
                g.dispose();
            }
        }
    }

    private String valueOrZero(Object value) {
        return value == null ? "0" : value.toString();
    }

    private void renderRecent(List<Map<String, Object>> sales, Object selectedId) {
        List<Map<String, Object>> sorted = new ArrayList<>(sales);
        sorted.sort(Comparator.comparing(this::transactionDate, Comparator.nullsLast(Comparator.reverseOrder())));
        recentModel.setRowCount(0);
        int row = 0;
        int selectedRow = -1;
        for (Map<String, Object> sale : sorted.stream().limit(5).toList()) {
            recentModel.addRow(new Object[]{sale.get("idPenjualan"), formatDate(sale.get("tanggalPenjualan")),
                sale.get("namaPegawai"), OrderNames.fromSale(sale), currency.format(decimal(sale.get("total")))});
            if (selectedId != null && selectedId.equals(sale.get("idPenjualan"))) selectedRow = row;
            row++;
        }
        if (selectedRow >= 0) recentTable.setRowSelectionInterval(selectedRow, selectedRow);
    }

    private void showSelectedRecentOrder() {
        int selected = recentTable.getSelectedRow();
        if (selected < 0 || recentDetailInProgress) return;
        int modelRow = recentTable.convertRowIndexToModel(selected);
        Object value = recentModel.getValueAt(modelRow, 0);
        if (!(value instanceof Number id)) {
            feedback.setText("ID transaksi terbaru tidak valid.");
            feedback.setForeground(UiTheme.DANGER);
            return;
        }
        recentDetailInProgress = true;
        recentDetailButton.setEnabled(false);
        feedback.setText("Memuat produk pesanan #" + id + "…");
        feedback.setForeground(MUTED);
        apiClient.getPenjualan(id.longValue()).whenComplete((sale, error) -> SwingUtilities.invokeLater(() -> {
            recentDetailInProgress = false;
            Object currentId = selectedRecentSaleId();
            recentDetailButton.setEnabled(currentId != null);
            if (!(currentId instanceof Number number) || number.longValue() != id.longValue()) {
                feedback.setText("Pilihan transaksi berubah; detail lama tidak ditampilkan.");
                feedback.setForeground(MUTED);
                return;
            }
            if (error != null) {
                feedback.setText("Gagal memuat pesanan: " + errorMessage(error));
                feedback.setForeground(UiTheme.DANGER);
            } else {
                feedback.setText("Detail pesanan #" + id + " berhasil dimuat.");
                feedback.setForeground(UiTheme.SUCCESS);
                DetailPesananDialog.show(this, sale);
            }
        }));
    }

    private Object selectedRecentSaleId() {
        int selectedRow = recentTable.getSelectedRow();
        if (selectedRow < 0) return null;
        return recentModel.getValueAt(recentTable.convertRowIndexToModel(selectedRow), 0);
    }

    private boolean isCompleted(Map<String, Object> sale) {
        return "selesai".equalsIgnoreCase(String.valueOf(sale.get("status")));
    }

    private LocalDateTime transactionDate(Map<String, Object> sale) {
        Object value = sale.get("tanggalPenjualan");
        if (value == null) return null;
        try {
            return LocalDateTime.parse(value.toString(), inputDate);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private String formatDate(Object value) {
        LocalDateTime date = transactionDate(Map.of("tanggalPenjualan", value == null ? "" : value));
        return date == null ? "-" : date.format(outputDate);
    }

    private static BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }

    private String errorMessage(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException)
                && cause.getCause() != null) cause = cause.getCause();
        if (cause instanceof ApiClient.ApiException apiError) {
            return "HTTP " + apiError.getStatusCode() + ": " + apiError.getMessage();
        }
        return cause.getMessage() == null ? cause.toString() : cause.getMessage();
    }

    private void setFeedback(String message, Color color) {
        feedback.setText(message);
        feedback.setForeground(color);
    }

    static final class ResponsiveCardLayout implements LayoutManager2 {
        private final int horizontalGap;
        private final int verticalGap;
        private final int minimumCardWidth;
        private final int cardHeight;

        ResponsiveCardLayout(int horizontalGap, int verticalGap, int minimumCardWidth, int cardHeight) {
            this.horizontalGap = horizontalGap;
            this.verticalGap = verticalGap;
            this.minimumCardWidth = minimumCardWidth;
            this.cardHeight = cardHeight;
        }

        @Override public void addLayoutComponent(Component component, Object constraints) { }
        @Override public void addLayoutComponent(String name, Component component) { }
        @Override public void removeLayoutComponent(Component component) { }
        @Override public float getLayoutAlignmentX(Container target) { return 0.0f; }
        @Override public float getLayoutAlignmentY(Container target) { return 0.0f; }
        @Override public void invalidateLayout(Container target) { }

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            Insets insets = parent.getInsets();
            int width = parent.getWidth();
            if (width <= 0 && parent.getParent() != null) width = parent.getParent().getWidth();
            int columns = width <= 0 ? 4 : columnsFor(Math.max(0, width - insets.left - insets.right));
            int rows = rowCount(parent.getComponentCount(), columns);
            int preferredWidth = width > 0 ? width
                    : minimumCardWidth * 4 + horizontalGap * 3 + insets.left + insets.right;
            return new Dimension(preferredWidth, rows * cardHeight + Math.max(0, rows - 1) * verticalGap
                    + insets.top + insets.bottom);
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            Insets insets = parent.getInsets();
            return new Dimension(minimumCardWidth + insets.left + insets.right,
                    cardHeight + insets.top + insets.bottom);
        }

        @Override
        public Dimension maximumLayoutSize(Container target) {
            return new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE);
        }

        @Override
        public void layoutContainer(Container parent) {
            Insets insets = parent.getInsets();
            int availableWidth = Math.max(0, parent.getWidth() - insets.left - insets.right);
            int columns = columnsFor(availableWidth);
            int count = parent.getComponentCount();
            int rows = rowCount(count, columns);
            int cellWidth = columns == 0 ? 0
                    : Math.max(0, (availableWidth - (columns - 1) * horizontalGap) / columns);
            for (int index = 0; index < count; index++) {
                int row = index / columns;
                int column = index % columns;
                int x = insets.left + column * (cellWidth + horizontalGap);
                int y = insets.top + row * (cardHeight + verticalGap);
                int width = column == columns - 1
                        ? availableWidth - column * (cellWidth + horizontalGap) : cellWidth;
                parent.getComponent(index).setBounds(x, y, width, cardHeight);
            }
            int requiredHeight = rows * cardHeight + Math.max(0, rows - 1) * verticalGap
                    + insets.top + insets.bottom;
            if (parent.getHeight() != requiredHeight) {
                java.awt.EventQueue.invokeLater(parent::revalidate);
            }
        }

        private int columnsFor(int availableWidth) {
            for (int columns = 4; columns > 1; columns--) {
                int requiredWidth = minimumCardWidth * columns + horizontalGap * (columns - 1);
                if (availableWidth >= requiredWidth) return columns;
            }
            return 1;
        }

        private int rowCount(int componentCount, int columns) {
            return componentCount == 0 ? 0 : (componentCount + columns - 1) / columns;
        }
    }
}
