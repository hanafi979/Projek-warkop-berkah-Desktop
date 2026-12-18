package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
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
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JComponent;
import javax.swing.JProgressBar;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

public class DashboardPanel extends JPanel {

    private static final Color TEXT = UiTheme.TEXT;
    private static final Color MUTED = UiTheme.MUTED;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Jakarta");
    private static final Locale INDONESIAN = Locale.forLanguageTag("id-ID");
    /** UI alert threshold only; the API/schema has no configured reorder level. */
    static final int LOW_STOCK_THRESHOLD = 5;
    private final ApiClient apiClient;
    private final NumberFormat currency = NumberFormat.getCurrencyInstance(INDONESIAN);
    private final DateTimeFormatter chartDate = DateTimeFormatter.ofPattern("dd MMM", INDONESIAN);
    private final JLabel productsValue = valueLabel();
    private final JLabel todayRevenueValue = valueLabel();
    private final JLabel todayTransactionsValue = valueLabel();
    private final JLabel feedback = new JLabel(" ");
    private final JLabel chartFeedback = new JLabel("Grafik akan dimuat dari API.");
    private final JPanel summaryCards = new JPanel(new ResponsiveCardLayout(12, 12, 230, 126));
    private final JLabel lowStockEmptyState = new JLabel("Memuat data stok produk…", SwingConstants.CENTER);
    private final JPanel lowStockRows = new JPanel();
    private final JLabel bestSellerEmptyState = new JLabel("Memuat data penjualan…", SwingConstants.CENTER);
    private final JPanel bestSellerRows = new JPanel();
    private final JButton refreshButton = UiTheme.button("Refresh", Color.WHITE, TEXT);
    private final RevenueChart revenueChart = new RevenueChart();
    private final AtomicLong refreshVersion = new AtomicLong();
    private boolean refreshInProgress;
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
        UiTheme.styleFeedback(feedback);
        titleGroup.add(feedback, BorderLayout.SOUTH);
        header.add(titleGroup, BorderLayout.WEST);
        header.add(refreshButton, BorderLayout.EAST);
        return header;
    }

    private JPanel buildBody() {
        JPanel body = UiTheme.responsiveScrollablePanel(new BorderLayout(0, 18));
        body.setOpaque(false);
        summaryCards.setName("dashboard-statistics");
        summaryCards.setOpaque(false);
        summaryCards.add(summaryCard(new StatIcon(StatIcon.Kind.PRODUCT, UiTheme.PRIMARY), "Total Produk", productsValue, false));
        summaryCards.add(summaryCard(textStatIcon("Rp", UiTheme.COFFEE), "Pendapatan Hari Ini", todayRevenueValue, false));
        summaryCards.add(summaryCard(new StatIcon(StatIcon.Kind.TRANSACTION, UiTheme.SUCCESS), "Transaksi Hari Ini", todayTransactionsValue, false));
        summaryCards.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        summaryCards.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent event) {
                summaryCards.revalidate();
                if (summaryCards.getParent() != null) summaryCards.getParent().revalidate();
            }
        });

        JPanel bestSellerCard = buildBestSellerCard();

        JPanel middle = new JPanel(new DashboardMiddleLayout(16, 300, 230));
        middle.setName("dashboard-middle-panels");
        middle.setOpaque(false);
        middle.add(buildRevenueCard());
        middle.add(buildLowStockCard());
        middle.setPreferredSize(new Dimension(1, 250));
        middle.setMinimumSize(new Dimension(300, 230));
        middle.setMaximumSize(new Dimension(Integer.MAX_VALUE, 520));
        middle.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent event) {
                int preferredHeight = middle.getWidth() < 616 ? 476 : 250;
                if (middle.getPreferredSize().height != preferredHeight) {
                    middle.setPreferredSize(new Dimension(1, preferredHeight));
                    if (middle.getParent() != null) middle.getParent().revalidate();
                }
            }
        });

        JPanel stack = new JPanel();
        stack.setOpaque(false);
        stack.setLayout(new javax.swing.BoxLayout(stack, javax.swing.BoxLayout.Y_AXIS));
        stack.add(summaryCards);
        stack.add(Box.createVerticalStrut(16));
        stack.add(middle);
        stack.add(Box.createVerticalStrut(16));
        stack.add(bestSellerCard);
        summaryCards.setAlignmentX(LEFT_ALIGNMENT);
        middle.setAlignmentX(LEFT_ALIGNMENT);
        bestSellerCard.setAlignmentX(LEFT_ALIGNMENT);
        bestSellerCard.setPreferredSize(new Dimension(1, 250));
        bestSellerCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 320));
        body.add(stack, BorderLayout.CENTER);
        return body;
    }

    private JPanel buildBestSellerCard() {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setName("dashboard-best-seller-card");
        card.setBackground(UiTheme.CARD);
        card.setBorder(UiTheme.cardBorder());
        JPanel heading = new JPanel(new BorderLayout(0, 4));
        heading.setOpaque(false);
        JLabel title = new JLabel("Produk Terlaris");
        title.setName("dashboard-best-seller-title");
        UiTheme.styleSectionTitle(title);
        JLabel subtitle = new JLabel("Transaksi selesai · urut jumlah terjual, omzet dari subtotal detail");
        subtitle.setForeground(MUTED);
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        heading.add(title, BorderLayout.NORTH);
        heading.add(subtitle, BorderLayout.SOUTH);
        bestSellerRows.setName("dashboard-best-seller-list");
        bestSellerRows.setOpaque(false);
        bestSellerRows.setLayout(new javax.swing.BoxLayout(bestSellerRows, javax.swing.BoxLayout.Y_AXIS));
        bestSellerEmptyState.setName("dashboard-best-seller-empty-state");
        bestSellerEmptyState.setForeground(MUTED);
        bestSellerEmptyState.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        bestSellerRows.add(bestSellerEmptyState);
        JScrollPane scroll = new JScrollPane(bestSellerRows);
        scroll.setName("dashboard-best-seller-scroll");
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        card.add(heading, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
        return card;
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
        revenueChart.setName("dashboard-revenue-bar-chart");
        revenueChart.setPreferredSize(new Dimension(1, 205));
        revenueChart.setMinimumSize(new Dimension(0, 150));
        card.add(heading, BorderLayout.NORTH);
        card.add(revenueChart, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildLowStockCard() {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setName("dashboard-low-stock-card");
        card.setBackground(UiTheme.CARD);
        card.setBorder(UiTheme.cardBorder());
        JPanel heading = new JPanel(new BorderLayout(0, 4));
        heading.setOpaque(false);
        JLabel title = new JLabel("Produk dengan Stok Menipis");
        title.setName("dashboard-low-stock-title");
        UiTheme.styleSectionTitle(title);
        JLabel threshold = new JLabel("Batas tampilan: " + LOW_STOCK_THRESHOLD + " unit atau kurang");
        threshold.setForeground(MUTED);
        threshold.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        heading.add(title, BorderLayout.NORTH);
        heading.add(threshold, BorderLayout.SOUTH);
        lowStockRows.setName("dashboard-low-stock-list");
        lowStockRows.setOpaque(false);
        lowStockRows.setLayout(new javax.swing.BoxLayout(lowStockRows, javax.swing.BoxLayout.Y_AXIS));
        lowStockEmptyState.setName("dashboard-low-stock-empty-state");
        lowStockEmptyState.setForeground(MUTED);
        lowStockEmptyState.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lowStockRows.add(lowStockEmptyState);
        JScrollPane scroll = new JScrollPane(lowStockRows);
        scroll.setName("dashboard-low-stock-scroll");
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        card.add(heading, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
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
        titleLabel.setName("dashboard-stat-title");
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

    private CompletableFuture<Void> refresh() {
        if (refreshInProgress) return refreshCompletion;
        refreshInProgress = true;
        refreshCompletion = new CompletableFuture<>();
        CompletableFuture<Void> completion = refreshCompletion;
        long requestId = refreshVersion.incrementAndGet();
        refreshButton.setEnabled(false);
        productsValue.setText("…");
        todayRevenueValue.setText("…");
        todayTransactionsValue.setText("…");
        renderBestSellerLoading();
        revenueChart.clear();
        renderLowStockLoading();
        chartFeedback.setText("Memuat grafik pendapatan…");
        chartFeedback.setForeground(MUTED);
        setFeedback("Memuat ringkasan dashboard…", MUTED);
        CompletableFuture<Map<String, Object>> summaryRequest = apiClient.getDashboardSummary();
        CompletableFuture<List<Map<String, Object>>> transactionsRequest = apiClient.getRiwayatPenjualan();
        CompletableFuture<List<Map<String, Object>>> productsRequest = apiClient.getProduk();
        CompletableFuture.allOf(summaryRequest, transactionsRequest, productsRequest).whenComplete((ignored, ignoredError) ->
                SwingUtilities.invokeLater(() -> {
                    if (refreshVersion.get() != requestId) {
                        refreshInProgress = false;
                        completion.complete(null);
                        return;
                    }
                    refreshButton.setEnabled(true);
                    Throwable summaryError = failureOf(summaryRequest);
                    Throwable transactionsError = failureOf(transactionsRequest);
                    Throwable productsError = failureOf(productsRequest);
                    if (summaryError == null) {
                        Map<String, Object> summary = summaryRequest.join();
                        productsValue.setText(valueOrZero(summary.get("totalProduk")));
                    } else {
                        setSummaryUnavailable();
                    }
                    if (productsError == null) renderLowStock(productsRequest.join());
                    else renderLowStockError(productsError);
                    if (transactionsError == null) {
                        renderBestSellers(transactionsRequest.join());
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
                        renderBestSellerError(transactionsError);
                        showChartError(transactionsError);
                    }
                    if (summaryError != null) {
                        setFeedback("Gagal memuat ringkasan dashboard: " + errorMessage(summaryError), UiTheme.DANGER);
                    } else if (transactionsError != null) {
                        setFeedback("Ringkasan dimuat, tetapi data grafik gagal diambil.", UiTheme.DANGER);
                    } else if (productsError != null) {
                        setFeedback("Dashboard diperbarui, tetapi stok produk gagal dimuat.", UiTheme.DANGER);
                    } else {
                        setFeedback("Dashboard diperbarui dari API.", UiTheme.SUCCESS);
                    }
                    refreshInProgress = false;
                    if (summaryError != null) completion.completeExceptionally(summaryError);
                    else if (transactionsError != null) completion.completeExceptionally(transactionsError);
                    else if (productsError != null) completion.completeExceptionally(productsError);
                    else completion.complete(null);
                }));
        return completion;
    }

    boolean canAutoRefresh() { return !refreshInProgress; }

    CompletableFuture<?> refreshAutomatically() {
        return canAutoRefresh() ? refresh() : CompletableFuture.completedFuture(null);
    }

    private void setSummaryUnavailable() {
        productsValue.setText("—");
    }

    private void renderBestSellerLoading() {
        bestSellerRows.removeAll();
        bestSellerEmptyState.setText("Memuat data penjualan…");
        bestSellerRows.add(bestSellerEmptyState);
        bestSellerRows.revalidate();
        bestSellerRows.repaint();
    }

    private void renderBestSellerError(Throwable error) {
        bestSellerRows.removeAll();
        bestSellerEmptyState.setText("Data produk terlaris tidak dapat dimuat: " + errorMessage(error));
        bestSellerRows.add(bestSellerEmptyState);
        bestSellerRows.revalidate();
        bestSellerRows.repaint();
    }

    private void renderBestSellers(List<Map<String, Object>> sales) {
        bestSellerRows.removeAll();
        List<BestSellerProduct> products = calculateBestSellers(sales);
        if (products.isEmpty()) {
            bestSellerEmptyState.setText("Belum ada rincian produk dari transaksi selesai.");
            bestSellerRows.add(bestSellerEmptyState);
        } else {
            long maximumQuantity = products.get(0).quantity();
            int rank = 1;
            for (BestSellerProduct product : products) {
                bestSellerRows.add(bestSellerRow(rank++, product, maximumQuantity));
            }
        }
        bestSellerRows.revalidate();
        bestSellerRows.repaint();
    }

    private JPanel bestSellerRow(int rank, BestSellerProduct product, long maximumQuantity) {
        JPanel row = new JPanel(new BorderLayout(10, 5));
        row.setName("best-seller-row-" + rank);
        row.setOpaque(false);
        row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.BORDER),
                BorderFactory.createEmptyBorder(7, 2, 7, 2)));
        JLabel rankLabel = new JLabel(String.format("%02d", rank), SwingConstants.CENTER);
        rankLabel.setName("best-seller-rank");
        rankLabel.setOpaque(true);
        rankLabel.setBackground(rank == 1 ? UiTheme.ACCENT_SOFT : UiTheme.SURFACE_MUTED);
        rankLabel.setForeground(rank == 1 ? UiTheme.COFFEE : MUTED);
        rankLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        rankLabel.setPreferredSize(new Dimension(34, 30));

        JPanel details = new JPanel(new BorderLayout(0, 5));
        details.setOpaque(false);
        JPanel labels = new JPanel(new BorderLayout(8, 0));
        labels.setOpaque(false);
        JLabel name = new JLabel(product.name());
        name.setName("best-seller-product-name");
        name.setForeground(TEXT);
        name.setFont(new Font("Segoe UI", Font.BOLD, 12));
        name.setToolTipText(product.name());
        JLabel sales = new JLabel(product.quantity() + " terjual");
        sales.setName("best-seller-quantity");
        sales.setForeground(MUTED);
        sales.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        labels.add(name, BorderLayout.CENTER);
        labels.add(sales, BorderLayout.EAST);

        int progressMaximum = (int) Math.min(Integer.MAX_VALUE, Math.max(1, maximumQuantity));
        JProgressBar progress = new JProgressBar(0, progressMaximum);
        progress.setName("best-seller-progress");
        progress.setValue((int) Math.min(Integer.MAX_VALUE, product.quantity()));
        progress.setStringPainted(false);
        progress.setBorderPainted(false);
        progress.setForeground(rank == 1 ? UiTheme.COFFEE : UiTheme.PRIMARY);
        progress.setBackground(UiTheme.SURFACE_MUTED);
        progress.setPreferredSize(new Dimension(1, 8));
        details.add(labels, BorderLayout.NORTH);
        details.add(progress, BorderLayout.CENTER);

        JLabel revenue = new JLabel(currency.format(product.revenue()));
        revenue.setName("best-seller-revenue");
        revenue.setForeground(UiTheme.PRIMARY);
        revenue.setFont(new Font("Segoe UI", Font.BOLD, 12));
        row.add(rankLabel, BorderLayout.WEST);
        row.add(details, BorderLayout.CENTER);
        row.add(revenue, BorderLayout.EAST);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
        return row;
    }

    static List<BestSellerProduct> calculateBestSellers(List<Map<String, Object>> sales) {
        record Totals(long quantity, BigDecimal revenue) { }
        Map<String, Totals> totals = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Set<Object> seenSales = new HashSet<>();
        for (Map<String, Object> sale : sales) {
            if (!"selesai".equalsIgnoreCase(String.valueOf(sale.get("status")))) continue;
            if (!(sale.get("pembayaran") instanceof Map<?, ?>)) continue;
            Object saleId = sale.get("idPenjualan");
            if (saleId != null && !seenSales.add(saleId)) continue;
            if (!(sale.get("detail") instanceof List<?> details)) continue;
            for (Object value : details) {
                if (!(value instanceof Map<?, ?> detail)) continue;
                Object rawName = detail.get("namaProduk");
                if (rawName == null || rawName.toString().isBlank()) continue;
                long quantity;
                BigDecimal subtotal;
                try {
                    quantity = new BigDecimal(String.valueOf(detail.get("kuantitas"))).longValueExact();
                    Object rawSubtotal = detail.get("subtotal");
                    if (rawSubtotal != null) {
                        subtotal = new BigDecimal(rawSubtotal.toString());
                    } else if (detail.get("hargaSatuan") != null) {
                        subtotal = new BigDecimal(detail.get("hargaSatuan").toString())
                                .multiply(BigDecimal.valueOf(quantity));
                    } else {
                        continue;
                    }
                } catch (NumberFormatException | ArithmeticException invalidDetail) {
                    continue;
                }
                if (quantity <= 0 || subtotal.signum() < 0) continue;
                String name = rawName.toString().trim();
                Totals previous = totals.getOrDefault(name, new Totals(0, BigDecimal.ZERO));
                try {
                    totals.put(name, new Totals(Math.addExact(previous.quantity(), quantity),
                            previous.revenue().add(subtotal)));
                } catch (ArithmeticException overflow) {
                    // Ignore malformed aggregate overflow rather than showing a fabricated ranking.
                    totals.remove(name);
                }
            }
        }
        return totals.entrySet().stream()
                .map(entry -> new BestSellerProduct(entry.getKey(), entry.getValue().quantity(), entry.getValue().revenue()))
                .sorted(Comparator.comparingLong(BestSellerProduct::quantity).reversed()
                        .thenComparing(BestSellerProduct::name, String.CASE_INSENSITIVE_ORDER))
                .limit(5)
                .toList();
    }

    record BestSellerProduct(String name, long quantity, BigDecimal revenue) { }

    private void renderLowStockLoading() {
        lowStockRows.removeAll();
        lowStockEmptyState.setText("Memuat data stok produk…");
        lowStockRows.add(lowStockEmptyState);
        lowStockRows.revalidate();
        lowStockRows.repaint();
    }

    private void renderLowStockError(Throwable error) {
        lowStockRows.removeAll();
        lowStockEmptyState.setText("Data stok tidak dapat dimuat: " + errorMessage(error));
        lowStockRows.add(lowStockEmptyState);
        lowStockRows.revalidate();
        lowStockRows.repaint();
    }

    private void renderLowStock(List<Map<String, Object>> products) {
        lowStockRows.removeAll();
        List<LowStockProduct> low = findLowStockProducts(products);
        if (low.isEmpty()) {
            lowStockEmptyState.setText("Tidak ada produk dengan stok " + LOW_STOCK_THRESHOLD + " unit atau kurang.");
            lowStockRows.add(lowStockEmptyState);
        } else {
            for (LowStockProduct product : low) {
                JPanel row = new JPanel(new BorderLayout(8, 0));
                row.setName("low-stock-row-" + product.name());
                row.setOpaque(false);
                row.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.BORDER),
                        BorderFactory.createEmptyBorder(7, 2, 7, 2)));
                JLabel name = new JLabel(product.name());
                name.setName("low-stock-product-name");
                name.setForeground(TEXT);
                name.setFont(new Font("Segoe UI", Font.BOLD, 12));
                name.setToolTipText(product.name());
                JLabel stock = new JLabel(product.outOfStock() ? "Habis · 0" : "Menipis · " + product.stock());
                stock.setName("low-stock-indicator");
                stock.setOpaque(true);
                stock.setBackground(product.outOfStock() ? UiTheme.DANGER : UiTheme.ACCENT_SOFT);
                stock.setForeground(product.outOfStock() ? Color.WHITE : UiTheme.COFFEE);
                stock.setFont(new Font("Segoe UI", Font.BOLD, 10));
                stock.setBorder(BorderFactory.createEmptyBorder(4, 7, 4, 7));
                row.add(name, BorderLayout.CENTER);
                row.add(stock, BorderLayout.EAST);
                row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
                lowStockRows.add(row);
            }
        }
        lowStockRows.revalidate();
        lowStockRows.repaint();
    }

    static List<LowStockProduct> findLowStockProducts(List<Map<String, Object>> products) {
        return products.stream()
                .filter(product -> isActiveProduct(product.get("aktif")))
                .map(product -> lowStockProduct(product))
                .filter(java.util.Objects::nonNull)
                .filter(product -> product.stock() <= LOW_STOCK_THRESHOLD)
                .sorted(Comparator.comparingInt(LowStockProduct::stock)
                        .thenComparing(LowStockProduct::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static LowStockProduct lowStockProduct(Map<String, Object> product) {
        Object stockValue = product.get("stok");
        Object nameValue = product.get("namaProduk");
        if (stockValue == null || nameValue == null || nameValue.toString().isBlank()) return null;
        try {
            int stock = new BigDecimal(stockValue.toString()).intValueExact();
            if (stock < 0) return null;
            return new LowStockProduct(nameValue.toString(), stock, stock == 0);
        } catch (NumberFormatException | ArithmeticException ignored) {
            return null;
        }
    }

    private static boolean isActiveProduct(Object active) {
        if (active instanceof Boolean value) return value;
        return active != null && "true".equalsIgnoreCase(active.toString());
    }

    record LowStockProduct(String name, int stock, boolean outOfStock) { }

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
                List<DailyRevenuePoint> points = data.points();
                double slotWidth = plotWidth / (double) points.size();
                int barWidth = Math.max(8, (int) Math.floor(slotWidth * 0.58));
                for (int i = 0; i < points.size(); i++) {
                    DailyRevenuePoint point = points.get(i);
                    double ratio = point.amount().doubleValue() / axisMax.doubleValue();
                    int barHeight = (int) Math.round(Math.max(0, Math.min(1, ratio)) * plotHeight);
                    int x = (int) Math.round(LEFT + slotWidth * i + (slotWidth - barWidth) / 2.0);
                    int y = TOP + plotHeight - barHeight;
                    g.setColor(i == points.size() - 1 ? UiTheme.COFFEE : UiTheme.PRIMARY);
                    if (barHeight > 0) {
                        g.fillRoundRect(x, y, barWidth, barHeight, 8, 8);
                    } else {
                        g.setColor(UiTheme.BORDER);
                        g.fillRoundRect(x, TOP + plotHeight - 2, barWidth, 2, 2, 2);
                    }
                    g.setColor(MUTED);
                    String label = axisDate.format(point.date());
                    int labelX = (int) Math.round(LEFT + slotWidth * i + (slotWidth - g.getFontMetrics().stringWidth(label)) / 2.0);
                    g.drawString(label, labelX, TOP + plotHeight + 22);
                }
            } finally {
                g.dispose();
            }
        }
    }

    private String valueOrZero(Object value) {
        return value == null ? "0" : value.toString();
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

    static final class DashboardMiddleLayout implements LayoutManager2 {
        private final int gap;
        private final int minimumColumnWidth;
        private final int minimumPanelHeight;

        DashboardMiddleLayout(int gap, int minimumColumnWidth, int minimumPanelHeight) {
            this.gap = gap;
            this.minimumColumnWidth = minimumColumnWidth;
            this.minimumPanelHeight = minimumPanelHeight;
        }

        @Override public void addLayoutComponent(Component component, Object constraints) { }
        @Override public void addLayoutComponent(String name, Component component) { }
        @Override public void removeLayoutComponent(Component component) { }
        @Override public float getLayoutAlignmentX(Container target) { return 0f; }
        @Override public float getLayoutAlignmentY(Container target) { return 0f; }
        @Override public void invalidateLayout(Container target) { }
        @Override public Dimension maximumLayoutSize(Container target) {
            return new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE);
        }

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            Insets insets = parent.getInsets();
            int width = parent.getWidth();
            if (width <= 0) width = minimumColumnWidth * 2 + gap + insets.left + insets.right;
            boolean sideBySide = width - insets.left - insets.right >= minimumColumnWidth * 2 + gap;
            int height = sideBySide ? minimumPanelHeight : minimumPanelHeight * 2 + gap;
            return new Dimension(width, height + insets.top + insets.bottom);
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            Insets insets = parent.getInsets();
            return new Dimension(minimumColumnWidth + insets.left + insets.right,
                    minimumPanelHeight * 2 + gap + insets.top + insets.bottom);
        }

        @Override
        public void layoutContainer(Container parent) {
            Insets insets = parent.getInsets();
            int x = insets.left;
            int y = insets.top;
            int width = Math.max(0, parent.getWidth() - insets.left - insets.right);
            int height = Math.max(0, parent.getHeight() - insets.top - insets.bottom);
            Component[] panels = parent.getComponents();
            if (panels.length == 0) return;
            if (panels.length == 1 || width >= minimumColumnWidth * 2 + gap) {
                int columnWidth = panels.length == 1 ? width : (width - gap) / 2;
                panels[0].setBounds(x, y, columnWidth, height);
                if (panels.length > 1) panels[1].setBounds(x + columnWidth + gap, y,
                        width - columnWidth - gap, height);
            } else {
                int panelHeight = Math.max(0, (height - gap) / panels.length);
                for (int index = 0; index < panels.length; index++) {
                    int panelY = y + index * (panelHeight + gap);
                    int actualHeight = index == panels.length - 1 ? y + height - panelY : panelHeight;
                    panels[index].setBounds(x, panelY, width, actualHeight);
                }
            }
        }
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
            // Dashboard has exactly three cards; cap the grid at three columns so
            // each card stretches across one complete row on wide screens.
            for (int columns = 3; columns > 1; columns--) {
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
