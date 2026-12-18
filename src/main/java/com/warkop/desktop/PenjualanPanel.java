package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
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
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.JToggleButton;
import javax.swing.ButtonGroup;
import javax.swing.plaf.basic.BasicToggleButtonUI;
import javax.swing.event.MouseInputAdapter;
import javax.swing.event.ListSelectionEvent;
import javax.swing.table.DefaultTableModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

public class PenjualanPanel extends JPanel {

    private static final Color TEXT = UiTheme.TEXT;
    private static final Color MUTED = UiTheme.MUTED;
    private static final Color BLUE = UiTheme.PRIMARY;
    private final ApiClient apiClient;
    private final Function<String, Boolean> qrisConfirmation;
    private final Consumer<String> successNotifier;
    private final DefaultTableModel productModel = new DefaultTableModel(
            new Object[]{"ID", "Nama Produk", "Harga", "Stok"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final DefaultTableModel cartModel = new DefaultTableModel(
            new Object[]{"ID", "Nama Produk", "Harga Satuan", "Kuantitas", "Subtotal"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable productTable = new JTable(productModel);
    private final JPanel menuGrid = new JPanel(UiTheme.responsiveGrid(170, 12, 12, 3));
    private final JPanel cartItemsPanel = new JPanel();
    private final JScrollPane cartItemsScroll = new JScrollPane(cartItemsPanel);
    private final JTextField menuSearch = new JTextField();
    private final JPanel categoryChipsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    private String selectedCategory = "Semua kategori";
    private final JLabel catalogFeedback = new JLabel(" ");
    private final JComboBox<String> saleProcess = new JComboBox<>(new String[]{"Bayar Sekarang", "Bayar Belakangan"});
    private final JComboBox<String> paymentMethod = new JComboBox<>(new String[]{"Tunai", "QRIS"});
    private final JToggleButton cashPayment = new JToggleButton("Tunai");
    private final JToggleButton qrisPayment = new JToggleButton("QRIS");
    private final JLabel cartCountLabel = new JLabel("0 item");
    private final JLabel subtotalLabel = new JLabel("Rp0");
    private final JSpinner quantitySpinner = new JSpinner(new SpinnerNumberModel(1, 1, 1, 1));
    private final JLabel totalLabel = new JLabel("Rp0");
    private final JLabel feedback = new JLabel(" ");
    private final JLabel paymentLabel = new JLabel("Metode pembayaran:");
    private final JButton addButton = UiTheme.button("Tambah ke Keranjang", UiTheme.PRIMARY, Color.WHITE);
    private final JButton checkoutButton = UiTheme.button("Simpan Transaksi", UiTheme.COFFEE, Color.WHITE);
    private final JButton removeCartButton = UiTheme.button("Hapus Item", UiTheme.ACCENT_SOFT, UiTheme.TEXT);
    private List<Map<String, Object>> products = new ArrayList<>();
    private final Map<Integer, Integer> cart = new LinkedHashMap<>();
    private final Map<Integer, Map<String, Object>> cartProductSnapshots = new LinkedHashMap<>();
    private Integer selectedCartProductId;
    private final NumberFormat currency = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID"));
    private boolean saleInProgress;
    private boolean productsLoading;
    private boolean productLoadFailed;

    public PenjualanPanel(ApiClient apiClient) {
        this(apiClient, null, null);
    }

    PenjualanPanel(ApiClient apiClient, Function<String, Boolean> qrisConfirmation,
            Consumer<String> successNotifier) {
        this.apiClient = apiClient;
        this.qrisConfirmation = qrisConfirmation == null ? this::confirmQrisPayment : qrisConfirmation;
        this.successNotifier = successNotifier == null ? this::showSaleSuccess : successNotifier;
        currency.setMaximumFractionDigits(0);
        setLayout(new BorderLayout(0, 18));
        setOpaque(false);
        add(buildHeader(), BorderLayout.NORTH);
        JScrollPane workspaceScroll = new JScrollPane(buildWorkspace());
        workspaceScroll.setBorder(BorderFactory.createEmptyBorder());
        workspaceScroll.setOpaque(false);
        workspaceScroll.getViewport().setOpaque(false);
        workspaceScroll.getVerticalScrollBar().setUnitIncrement(20);
        workspaceScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        add(workspaceScroll, BorderLayout.CENTER);
        saleProcess.addActionListener(event -> updatePaymentControls());
        paymentMethod.addActionListener(event -> syncPaymentButtons());
        cashPayment.addActionListener(event -> choosePayment("Tunai"));
        qrisPayment.addActionListener(event -> choosePayment("QRIS"));
        menuSearch.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { renderMenuCards(); }
            @Override public void removeUpdate(DocumentEvent event) { renderMenuCards(); }
            @Override public void changedUpdate(DocumentEvent event) { renderMenuCards(); }
        });
        updatePaymentControls();
        renderCart();
        loadProducts();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(0, 6));
        header.setOpaque(false);
        JLabel title = new JLabel("Kasir");
        UiTheme.stylePageTitle(title);
        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);
        titleRow.add(title, BorderLayout.WEST);
        JPanel status = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        status.setOpaque(false);
        JLabel date = new JLabel(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Jakarta"))
                .format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy",
                        java.util.Locale.forLanguageTag("id-ID"))));
        date.setForeground(MUTED);
        String cashier = apiClient.sessionManager().namaPegawai();
        JLabel identity = new JLabel(cashier == null || cashier.isBlank() ? "Kasir" : cashier);
        identity.setForeground(UiTheme.PRIMARY);
        identity.setFont(new Font("Segoe UI", Font.BOLD, 13));
        status.add(date);
        status.add(new JLabel("•"));
        status.add(identity);
        titleRow.add(status, BorderLayout.EAST);
        header.add(titleRow, BorderLayout.CENTER);
        return header;
    }

    private JPanel buildWorkspace() {
        JPanel workspace = UiTheme.responsiveScrollablePanel(new CashierWorkspaceLayout());
        workspace.setOpaque(false);
        JPanel catalog = buildProductCard();
        catalog.setName("cashier-catalog-panel");
        JPanel cart = buildCartCard();
        cart.setName("cashier-cart-panel");
        workspace.add(catalog);
        workspace.add(cart);
        return workspace;
    }

    private JPanel buildProductCard() {
        JPanel card = cardPanel();
        JPanel heading = new JPanel(new BorderLayout(0, 10));
        heading.setOpaque(false);
        JPanel headingRow = new JPanel(new BorderLayout());
        headingRow.setOpaque(false);
        JLabel label = sectionLabel("Pilih Menu");
        JButton refresh = button("Refresh Produk", Color.WHITE, TEXT);
        refresh.addActionListener(event -> loadProducts());
        headingRow.add(label, BorderLayout.WEST);
        headingRow.add(refresh, BorderLayout.EAST);
        JPanel filters = new JPanel(new BorderLayout(0, 8));
        filters.setOpaque(false);
        menuSearch.setToolTipText("Cari nama menu");
        menuSearch.putClientProperty("JTextField.placeholderText", "Cari menu…");
        UiTheme.styleInput(menuSearch);
        categoryChipsPanel.setOpaque(false);
        filters.add(menuSearch, BorderLayout.NORTH);
        filters.add(categoryChipsPanel, BorderLayout.CENTER);
        catalogFeedback.setForeground(MUTED);
        catalogFeedback.setFont(UiTheme.feedbackFont());
        JPanel filterStack = new JPanel(new BorderLayout(0, 6));
        filterStack.setOpaque(false);
        filterStack.add(filters, BorderLayout.NORTH);
        filterStack.add(catalogFeedback, BorderLayout.SOUTH);
        heading.add(headingRow, BorderLayout.NORTH);
        heading.add(filterStack, BorderLayout.CENTER);
        styleTable(productTable);
        productTable.getSelectionModel().addListSelectionListener(this::productSelectionChanged);
        productTable.setVisible(false);
        menuGrid.setOpaque(false);
        JScrollPane scroll = new JScrollPane(menuGrid);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        scroll.getViewport().setBackground(UiTheme.BACKGROUND);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        JPanel selector = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        selector.setOpaque(false);
        JLabel qtyLabel = new JLabel("Jumlah");
        qtyLabel.setForeground(TEXT);
        quantitySpinner.setPreferredSize(new Dimension(78, 36));
        addButton.addActionListener(event -> addSelectedProduct());
        addButton.setText("Tambahkan ke Keranjang");
        // Each product card has its own add control. Keep the shared quantity
        // selector available for keyboard/table selection, but avoid duplicating
        // the primary action beneath the catalog as in the old POS form.
        selector.add(qtyLabel);
        selector.add(quantitySpinner);
        card.add(heading, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
        card.add(selector, BorderLayout.SOUTH);
        return card;
    }

    private JPanel buildCartCard() {
        JPanel card = cardPanel();
        JPanel heading = new JPanel(new BorderLayout(0, 8));
        heading.setOpaque(false);
        JLabel label = sectionLabel("Keranjang Belanja");
        cartCountLabel.setForeground(MUTED);
        JPanel headingRow = new JPanel(new BorderLayout(8, 0));
        headingRow.setOpaque(false);
        headingRow.add(label, BorderLayout.WEST);
        headingRow.add(cartCountLabel, BorderLayout.EAST);
        heading.add(headingRow, BorderLayout.CENTER);
        cartItemsPanel.setLayout(new BoxLayout(cartItemsPanel, BoxLayout.Y_AXIS));
        cartItemsPanel.setOpaque(false);
        cartItemsScroll.setName("cart-items-scroll");
        cartItemsScroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        cartItemsScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        cartItemsScroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        cartItemsScroll.getViewport().setBackground(UiTheme.CARD);
        cartItemsScroll.getVerticalScrollBar().setUnitIncrement(16);
        // Only the list scrolls. renderCart() sizes it to the contents, capped at
        // two compact rows, so payment controls remain visible below it.
        cartItemsScroll.setPreferredSize(new Dimension(360, 54));

        JPanel summary = new JPanel(new BorderLayout(0, 7));
        summary.setOpaque(false);
        removeCartButton.addActionListener(event -> removeSelectedItem());
        removeCartButton.setEnabled(false);
        removeCartButton.setText("Hapus item");
        removeCartButton.setPreferredSize(new Dimension(92, 30));
        JPanel totalRow = new JPanel(new BorderLayout());
        totalRow.setOpaque(false);
        JLabel totalTitle = new JLabel("Total sementara");
        totalTitle.setForeground(MUTED);
        totalLabel.setFont(new Font("Segoe UI", Font.BOLD, 23));
        totalLabel.setForeground(TEXT);
        totalLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        totalRow.add(totalTitle, BorderLayout.WEST);
        totalRow.add(totalLabel, BorderLayout.EAST);
        JPanel itemCountRow = new JPanel(new BorderLayout());
        itemCountRow.setOpaque(false);
        JLabel itemTitle = new JLabel("Jumlah item");
        itemTitle.setForeground(MUTED);
        itemCountRow.add(itemTitle, BorderLayout.WEST);
        JPanel itemCountActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        itemCountActions.setOpaque(false);
        itemCountActions.add(cartCountLabel);
        itemCountActions.add(removeCartButton);
        itemCountRow.add(itemCountActions, BorderLayout.EAST);
        JPanel subtotalRow = new JPanel(new BorderLayout());
        subtotalRow.setOpaque(false);
        JLabel subtotalTitle = new JLabel("Subtotal");
        subtotalTitle.setForeground(MUTED);
        subtotalLabel.setForeground(TEXT);
        subtotalLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        subtotalRow.add(subtotalTitle, BorderLayout.WEST);
        subtotalRow.add(subtotalLabel, BorderLayout.EAST);
        JPanel processRow = new JPanel(new GridLayout(0, 1, 0, 4));
        processRow.setOpaque(false);
        JLabel processLabel = new JLabel("Proses pembayaran:");
        processLabel.setForeground(TEXT);
        saleProcess.setForeground(TEXT);
        saleProcess.setBackground(Color.WHITE);
        UiTheme.styleInput(saleProcess);
        processRow.add(processLabel);
        processRow.add(saleProcess);
        JPanel paymentRow = new JPanel(new BorderLayout(0, 6));
        paymentRow.setOpaque(false);
        paymentLabel.setForeground(TEXT);
        paymentMethod.setVisible(false); // Existing API value model; visible choices are the two buttons.
        ButtonGroup paymentChoices = new ButtonGroup();
        stylePaymentChoice(cashPayment);
        stylePaymentChoice(qrisPayment);
        paymentChoices.add(cashPayment);
        paymentChoices.add(qrisPayment);
        cashPayment.setSelected(true);
        JPanel choiceButtons = new JPanel(new GridLayout(1, 2, 8, 0));
        choiceButtons.setOpaque(false);
        choiceButtons.add(cashPayment);
        choiceButtons.add(qrisPayment);
        paymentRow.add(paymentLabel, BorderLayout.NORTH);
        paymentRow.add(choiceButtons, BorderLayout.CENTER);
        JPanel checkout = new JPanel(new BorderLayout(0, 6));
        checkout.setOpaque(false);
        checkoutButton.addActionListener(event -> submitSale());
        feedback.setForeground(MUTED);
        feedback.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        checkout.add(checkoutButton, BorderLayout.NORTH);
        checkout.add(feedback, BorderLayout.CENTER);
        JPanel summaryStack = new JPanel();
        summaryStack.setLayout(new BoxLayout(summaryStack, BoxLayout.Y_AXIS));
        summaryStack.setOpaque(false);
        for (JPanel section : List.of(itemCountRow, subtotalRow, totalRow, processRow, paymentRow, checkout)) {
            section.setAlignmentX(Component.LEFT_ALIGNMENT);
            summaryStack.add(section);
            summaryStack.add(Box.createVerticalStrut(4));
        }
        summary.add(summaryStack, BorderLayout.CENTER);
        card.add(heading, BorderLayout.NORTH);
        card.add(cartItemsScroll, BorderLayout.CENTER);
        card.add(summary, BorderLayout.SOUTH);
        return card;
    }

    private JPanel cardPanel() {
        JPanel card = new JPanel(new BorderLayout(0, 12));
        card.setBackground(Color.WHITE);
        card.setBorder(UiTheme.cardBorder());
        return card;
    }

    private JLabel sectionLabel(String text) {
        JLabel label = new JLabel(text);
        UiTheme.styleSectionTitle(label);
        return label;
    }

    private JButton button(String text, Color background, Color foreground) {
        return UiTheme.button(text, background, foreground);
    }

    private void styleTable(JTable table) {
        UiTheme.styleTable(table);
    }

    private void updatePaymentControls() {
        boolean payNow = "Bayar Sekarang".equals(saleProcess.getSelectedItem());
        paymentLabel.setEnabled(payNow && !saleInProgress);
        paymentMethod.setEnabled(payNow && !saleInProgress);
        cashPayment.setEnabled(payNow && !saleInProgress);
        qrisPayment.setEnabled(payNow && !saleInProgress);
        syncPaymentButtons();
    }

    private void stylePaymentChoice(JToggleButton button) {
        button.setUI(new BasicToggleButtonUI());
        button.setFont(new Font("Segoe UI", Font.BOLD, 13));
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.setFocusPainted(false);
        button.addChangeListener(event -> updatePaymentChoiceAppearance(button));
        updatePaymentChoiceAppearance(button);
    }

    private void updatePaymentChoiceAppearance(JToggleButton button) {
        boolean selected = button.isSelected();
        button.setBackground(selected ? UiTheme.PRIMARY_SOFT : UiTheme.CARD);
        button.setForeground(button.isEnabled() ? (selected ? UiTheme.PRIMARY : TEXT) : MUTED);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(selected ? UiTheme.PRIMARY : UiTheme.BORDER,
                        selected ? 2 : 1),
                BorderFactory.createEmptyBorder(8, 11, 8, 11)));
    }

    private void choosePayment(String method) {
        if (!paymentMethod.isEnabled()) return;
        paymentMethod.setSelectedItem(method);
        syncPaymentButtons();
    }

    private void syncPaymentButtons() {
        boolean cash = "Tunai".equals(paymentMethod.getSelectedItem());
        if (cashPayment.isSelected() != cash) cashPayment.setSelected(cash);
        if (qrisPayment.isSelected() == cash) qrisPayment.setSelected(!cash);
        updatePaymentChoiceAppearance(cashPayment);
        updatePaymentChoiceAppearance(qrisPayment);
    }

    private void setSaleInProgress(boolean inProgress) {
        saleInProgress = inProgress;
        checkoutButton.setEnabled(!saleInProgress && !cart.isEmpty());
        if (saleInProgress) addButton.setEnabled(false);
        else {
            Map<String, Object> selected = selectedProduct();
            addButton.setEnabled(selected != null && Boolean.TRUE.equals(selected.get("aktif"))
                    && number(selected.get("stok")) > 0);
        }
        quantitySpinner.setEnabled(!saleInProgress);
        saleProcess.setEnabled(!saleInProgress);
        updatePaymentControls();
        renderCart();
    }

    private CompletableFuture<Void> loadProducts() {
        return loadProducts(false);
    }

    private CompletableFuture<Void> loadProducts(boolean automatic) {
        if (productsLoading) return CompletableFuture.completedFuture(null);
        productsLoading = true;
        Object selectedId = selectedProductId();
        feedback.setText("Memuat data produk…");
        catalogFeedback.setText("Memuat katalog menu dari API…");
        CompletableFuture<Void> completion = new CompletableFuture<>();
        apiClient.getProduk().whenComplete((items, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                productLoadFailed = true;
                catalogFeedback.setText("Menu gagal dimuat. Periksa koneksi API lalu refresh.");
                catalogFeedback.setForeground(UiTheme.DANGER);
                if (automatic) {
                    feedback.setText("Gagal memuat produk: " + errorMessage(error));
                    feedback.setForeground(UiTheme.DANGER);
                } else showApiError("Gagal memuat produk", error);
            } else if (automatic && (!cart.isEmpty() || saleInProgress)) {
                // The cart may have become active while the asynchronous GET was in flight.
            } else {
                productLoadFailed = false;
                products = items;
                refreshCartProductSnapshots();
                productModel.setRowCount(0);
                for (Map<String, Object> product : products) {
                    Object price = product.get("harga");
                    productModel.addRow(new Object[]{product.get("idProduk"), product.get("namaProduk"),
                        price == null ? "-" : currency.format(new BigDecimal(price.toString())), product.get("stok")});
                }
                refreshCategoryChoices();
                renderMenuCards();
                renderCart();
                restoreProductSelection(selectedId);
                updateAddButton();
                feedback.setText(products.size() + " produk dimuat.");
                feedback.setForeground(MUTED);
            }
            productsLoading = false;
            if (error == null) completion.complete(null);
            else completion.completeExceptionally(error);
        }));
        return completion;
    }

    boolean canAutoRefreshProducts() {
        return !productsLoading && shouldAutoRefreshProducts(cart.isEmpty(), saleInProgress);
    }

    CompletableFuture<?> refreshProductsAutomatically() {
        return canAutoRefreshProducts() ? loadProducts(true) : CompletableFuture.completedFuture(null);
    }

    static boolean shouldAutoRefreshProducts(boolean cartEmpty, boolean saleInProgress) {
        return cartEmpty && !saleInProgress;
    }

    private Object selectedProductId() {
        int selected = productTable.getSelectedRow();
        if (selected < 0) return null;
        int modelRow = productTable.convertRowIndexToModel(selected);
        return modelRow >= 0 && modelRow < products.size() ? products.get(modelRow).get("idProduk") : null;
    }

    private void restoreProductSelection(Object id) {
        if (id == null) return;
        for (int row = 0; row < products.size(); row++) {
            if (id.equals(products.get(row).get("idProduk"))) {
                int viewRow = productTable.convertRowIndexToView(row);
                if (viewRow >= 0) productTable.setRowSelectionInterval(viewRow, viewRow);
                return;
            }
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

    private void productSelectionChanged(ListSelectionEvent event) {
        if (!event.getValueIsAdjusting()) {
            updateAddButton();
            renderMenuCards();
        }
    }

    private void refreshCategoryChoices() {
        java.util.TreeSet<String> categories = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Map<String, Object> product : products) {
            Object value = product.get("namaKategori");
            if (value != null && !value.toString().isBlank()) categories.add(value.toString());
        }
        if (!"Semua kategori".equals(selectedCategory)
                && categories.stream().noneMatch(category -> category.equalsIgnoreCase(selectedCategory))) {
            selectedCategory = "Semua kategori";
        }
        categoryChipsPanel.removeAll();
        List<String> options = new ArrayList<>();
        options.add("Semua kategori");
        options.addAll(categories);
        for (String category : options) {
            boolean active = category.equalsIgnoreCase(selectedCategory);
            JButton chip = UiTheme.button(category,
                    active ? UiTheme.PRIMARY : UiTheme.SURFACE_MUTED,
                    active ? Color.WHITE : TEXT);
            chip.setName("category-chip-" + category.replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-|-$", ""));
            chip.getAccessibleContext().setAccessibleName("Filter kategori " + category);
            chip.setToolTipText(category);
            chip.addActionListener(event -> {
                selectedCategory = category;
                renderMenuCards();
                refreshCategoryChoices();
            });
            categoryChipsPanel.add(chip);
        }
        categoryChipsPanel.revalidate();
        categoryChipsPanel.repaint();
    }

    private void renderMenuCards() {
        if (menuGrid == null) return;
        menuGrid.removeAll();
        String query = menuSearch.getText().trim().toLowerCase(Locale.ROOT);
        int visible = 0;
        for (int modelRow = 0; modelRow < products.size(); modelRow++) {
            Map<String, Object> product = products.get(modelRow);
            String name = string(product.get("namaProduk"));
            String category = string(product.get("namaKategori"));
            if (!query.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(query)) continue;
            if (!"Semua kategori".equals(selectedCategory)
                    && !selectedCategory.equalsIgnoreCase(category)) continue;
            visible++;
            int row = modelRow;
            boolean available = Boolean.TRUE.equals(product.get("aktif")) && number(product.get("stok")) > 0;
            int inCart = cart.getOrDefault(number(product.get("idProduk")), 0);
            JPanel productCard = new JPanel(new BorderLayout(0, 9));
            productCard.setName("menu-product-" + number(product.get("idProduk")));
            productCard.setBackground(UiTheme.CARD);
            productCard.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(inCart > 0 ? UiTheme.ACCENT : UiTheme.BORDER,
                            inCart > 0 ? 2 : 1),
                    BorderFactory.createEmptyBorder(8, 10, 8, 10)));
            JPanel cardText = new JPanel(new BorderLayout(0, 5));
            cardText.setOpaque(false);
            JLabel productName = new JLabel(name);
            productName.setForeground(TEXT);
            productName.setFont(new Font("Segoe UI", Font.BOLD, 14));
            productName.setToolTipText(name);
            JPanel cardBadges = new JPanel(new BorderLayout(6, 0));
            cardBadges.setOpaque(false);
            JLabel meta = new JLabel(category.isBlank() ? "Menu" : category);
            meta.setForeground(MUTED);
            meta.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            JLabel quantityBadge = new JLabel(inCart > 0 ? "Di keranjang: " + inCart : " ");
            quantityBadge.setForeground(UiTheme.PRIMARY);
            quantityBadge.setFont(new Font("Segoe UI", Font.BOLD, 11));
            quantityBadge.setHorizontalAlignment(SwingConstants.RIGHT);
            cardBadges.add(meta, BorderLayout.CENTER);
            cardBadges.add(quantityBadge, BorderLayout.EAST);
            cardText.add(productName, BorderLayout.NORTH);
            cardText.add(cardBadges, BorderLayout.SOUTH);
            JLabel price = new JLabel(product.get("harga") == null ? "-"
                    : currency.format(new BigDecimal(product.get("harga").toString())));
            price.setForeground(UiTheme.PRIMARY);
            price.setFont(new Font("Segoe UI", Font.BOLD, 15));
            JLabel stock = new JLabel(available ? "Stok " + number(product.get("stok"))
                    : Boolean.TRUE.equals(product.get("aktif")) ? "Stok habis" : "Nonaktif");
            stock.setForeground(available ? UiTheme.SUCCESS : UiTheme.DANGER);
            stock.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            JPanel lower = new JPanel(new BorderLayout(5, 0));
            lower.setOpaque(false);
            JPanel priceStack = new JPanel(new java.awt.GridLayout(0, 1, 0, 3));
            priceStack.setOpaque(false);
            priceStack.add(price);
            priceStack.add(stock);
            JButton add = UiTheme.button(available ? "Tambah" : "Habis",
                    available ? UiTheme.PRIMARY : UiTheme.SURFACE_MUTED,
                    available ? Color.WHITE : UiTheme.MUTED);
            add.setName("menu-add-" + number(product.get("idProduk")));
            add.setEnabled(available);
            add.addActionListener(event -> {
                productTable.setRowSelectionInterval(row, row);
                quantitySpinner.setValue(1);
                addSelectedProduct();
            });
            lower.add(priceStack, BorderLayout.CENTER);
            lower.add(add, BorderLayout.EAST);
            productCard.add(cardText, BorderLayout.NORTH);
            productCard.add(lower, BorderLayout.SOUTH);
            productCard.setPreferredSize(new Dimension(190, 108));
            menuGrid.add(productCard);
        }
        catalogFeedback.setText(productLoadFailed ? "Menu gagal dimuat. Periksa koneksi API lalu refresh."
                : products.isEmpty() ? (productsLoading ? "Memuat menu dari server…" : "Belum ada menu tersedia.")
                : visible == 0 ? "Menu tidak ditemukan. Coba kata kunci atau kategori lain."
                : visible + " menu ditampilkan dari data server.");
        catalogFeedback.setForeground(productLoadFailed ? UiTheme.DANGER : MUTED);
        menuGrid.revalidate();
        menuGrid.repaint();
    }

    private void updateAddButton() {
        Map<String, Object> selected = selectedProduct();
        boolean available = selected != null && Boolean.TRUE.equals(selected.get("aktif"))
                && number(selected.get("stok")) > 0;
        addButton.setEnabled(available && !saleInProgress);
        if (selected == null) quantitySpinner.setModel(new SpinnerNumberModel(1, 1, 1, 1));
        else {
            int stock = Math.max(1, number(selected.get("stok")));
            quantitySpinner.setModel(new SpinnerNumberModel(1, 1, stock, 1));
            if (!Boolean.TRUE.equals(selected.get("aktif"))) feedback.setText("Produk nonaktif tidak dapat ditambahkan.");
            else if (number(selected.get("stok")) == 0) feedback.setText("Stok produk habis.");
        }
    }

    private Map<String, Object> selectedProduct() {
        int selected = productTable.getSelectedRow();
        if (selected < 0) return null;
        return products.get(productTable.convertRowIndexToModel(selected));
    }

    private void addSelectedProduct() {
        if (saleInProgress) return;
        Map<String, Object> product = selectedProduct();
        if (product == null) return;
        if (!Boolean.TRUE.equals(product.get("aktif"))) {
            showError("Produk nonaktif tidak dapat ditambahkan ke keranjang.");
            return;
        }
        int stock = number(product.get("stok"));
        if (stock <= 0) {
            showError("Produk ini sedang kehabisan stok.");
            return;
        }
        int id = number(product.get("idProduk"));
        int requested = (Integer) quantitySpinner.getValue();
        int alreadyInCart = cart.getOrDefault(id, 0);
        if (alreadyInCart + requested > stock) {
            showError("Kuantitas melebihi stok yang tersedia (" + stock + ").");
            return;
        }
        cart.put(id, alreadyInCart + requested);
        cartProductSnapshots.put(id, new LinkedHashMap<>(product));
        selectedCartProductId = null;
        renderCart();
        renderMenuCards();
        feedback.setText("Produk ditambahkan ke keranjang.");
        feedback.setForeground(UiTheme.SUCCESS);
    }

    private void removeSelectedItem() {
        if (saleInProgress) return;
        if (selectedCartProductId == null || !cart.containsKey(selectedCartProductId)) {
            setFeedback("Pilih baris item keranjang yang akan dihapus.", MUTED);
            return;
        }
        removeCartItem(selectedCartProductId);
    }

    private void renderCart() {
        cartModel.setRowCount(0);
        cartItemsPanel.removeAll();
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<Integer, Integer> entry : cart.entrySet()) {
            int id = entry.getKey();
            Map<String, Object> product = cartDisplayProduct(id);
            if (product == null) {
                product = Map.of("namaProduk", "Produk tidak tersedia (ID " + id + ")");
            }
            BigDecimal price = money(product.get("harga"));
            BigDecimal subtotal = price.multiply(BigDecimal.valueOf(entry.getValue()));
            total = total.add(subtotal);
            String name = string(product.get("namaProduk"));
            cartModel.addRow(new Object[]{id, name, currency.format(price), entry.getValue(), currency.format(subtotal)});
            cartItemsPanel.add(createCartLine(id, name, price, entry.getValue(), subtotal));
        }
        if (cart.isEmpty()) {
            JLabel empty = new JLabel("<html><div style='text-align:center'>Keranjang masih kosong.<br>"
                    + "Pilih produk dari katalog untuk memulai.</div></html>",
                    SwingConstants.CENTER);
            empty.setName("cart-empty-state");
            empty.setForeground(MUTED);
            empty.setFont(new Font("Segoe UI", Font.PLAIN, 13));
            empty.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
            empty.setAlignmentX(Component.CENTER_ALIGNMENT);
            cartItemsPanel.add(empty);
        }
        // The two-line empty-state label plus its padding needs a little more than 54px;
        // this keeps the text fully visible without showing a needless scrollbar.
        int listHeight = cart.isEmpty() ? 68 : Math.min(184, cart.size() * 92);
        cartItemsScroll.setPreferredSize(new Dimension(360, listHeight));
        totalLabel.setText(currency.format(total));
        int itemCount = cart.values().stream().mapToInt(Integer::intValue).sum();
        cartCountLabel.setText(itemCount + " item");
        subtotalLabel.setText(currency.format(total));
        checkoutButton.setEnabled(!saleInProgress && !cart.isEmpty());
        removeCartButton.setEnabled(!saleInProgress && selectedCartProductId != null
                && cart.containsKey(selectedCartProductId));
        cartItemsPanel.revalidate();
        cartItemsPanel.repaint();
        cartItemsScroll.revalidate();
        revalidate();
        repaint();
    }

    private JPanel createCartLine(int id, String name, BigDecimal price, int quantity, BigDecimal subtotal) {
        boolean selected = Objects.equals(selectedCartProductId, id);
        JPanel line = new JPanel(new BorderLayout(8, 8));
        line.setName("cart-item-" + id);
        line.setBackground(selected ? UiTheme.PRIMARY_SOFT : Color.WHITE);
        line.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(selected ? UiTheme.ACCENT : UiTheme.BORDER, selected ? 2 : 1),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
        line.setAlignmentX(Component.LEFT_ALIGNMENT);

        JTextArea itemName = new JTextArea(name);
        itemName.setName("cart-item-name-" + id);
        itemName.setEditable(false);
        itemName.setFocusable(false);
        itemName.setOpaque(false);
        itemName.setLineWrap(true);
        itemName.setWrapStyleWord(true);
        itemName.setFont(new Font("Segoe UI", Font.BOLD, 13));
        itemName.setForeground(TEXT);
        itemName.setToolTipText(name);
        itemName.setRows(2);

        JButton remove = UiTheme.button("Hapus", UiTheme.DANGER_SOFT, UiTheme.DANGER);
        remove.setName("cart-remove-" + id);
        remove.getAccessibleContext().setAccessibleName("Hapus " + name + " dari keranjang");
        remove.addActionListener(event -> removeCartItem(id));
        JPanel titleRow = new JPanel(new BorderLayout(8, 0));
        titleRow.setOpaque(false);
        titleRow.add(itemName, BorderLayout.CENTER);
        titleRow.add(remove, BorderLayout.EAST);

        JLabel unitPrice = new JLabel(currency.format(price) + " / item");
        unitPrice.setForeground(MUTED);
        unitPrice.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        JPanel quantityControls = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
        quantityControls.setOpaque(false);
        JButton decrease = UiTheme.button("−", UiTheme.SURFACE_RAISED, TEXT);
        decrease.setName("cart-quantity-decrease-" + id);
        decrease.getAccessibleContext().setAccessibleName("Kurangi kuantitas " + name);
        decrease.setEnabled(quantity > 1 && !saleInProgress);
        decrease.addActionListener(event -> changeCartQuantity(id, -1));
        JLabel quantityLabel = new JLabel("" + quantity, SwingConstants.CENTER);
        quantityLabel.setName("cart-quantity-" + id);
        quantityLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        quantityLabel.setForeground(TEXT);
        quantityLabel.setPreferredSize(new Dimension(28, 30));
        JButton increase = UiTheme.button("+", UiTheme.PRIMARY_SOFT, UiTheme.PRIMARY);
        increase.setName("cart-quantity-increase-" + id);
        increase.getAccessibleContext().setAccessibleName("Tambah kuantitas " + name);
        Map<String, Object> currentProduct = productById(id);
        increase.setEnabled(!saleInProgress && currentProduct != null
                && quantity < number(currentProduct.get("stok")));
        increase.addActionListener(event -> changeCartQuantity(id, 1));
        quantityControls.add(decrease);
        quantityControls.add(quantityLabel);
        quantityControls.add(increase);

        JLabel lineSubtotal = new JLabel(currency.format(subtotal), SwingConstants.RIGHT);
        lineSubtotal.setName("cart-subtotal-" + id);
        lineSubtotal.setFont(new Font("Segoe UI", Font.BOLD, 14));
        lineSubtotal.setForeground(UiTheme.PRIMARY);
        JPanel detailRow = new JPanel(new BorderLayout(6, 0));
        detailRow.setOpaque(false);
        detailRow.add(unitPrice, BorderLayout.WEST);
        detailRow.add(quantityControls, BorderLayout.CENTER);
        detailRow.add(lineSubtotal, BorderLayout.EAST);

        line.add(titleRow, BorderLayout.NORTH);
        line.add(detailRow, BorderLayout.SOUTH);
        MouseInputAdapter select = new MouseInputAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent event) { selectCartItem(id); }
        };
        addSelectionListenerRecursively(line, select);
        line.setMaximumSize(new Dimension(Integer.MAX_VALUE, 92));
        remove.setEnabled(!saleInProgress);
        return line;
    }

    private void addSelectionListenerRecursively(Component component, MouseInputAdapter listener) {
        component.addMouseListener(listener);
        if (component instanceof java.awt.Container container) {
            for (Component child : container.getComponents()) {
                if (!(child instanceof JButton)) addSelectionListenerRecursively(child, listener);
            }
        }
    }

    private void selectCartItem(int id) {
        if (!cart.containsKey(id) || saleInProgress) return;
        selectedCartProductId = id;
        renderCart();
    }

    private void removeCartItem(int id) {
        if (saleInProgress || !cart.containsKey(id)) return;
        cart.remove(id);
        cartProductSnapshots.remove(id);
        if (Objects.equals(selectedCartProductId, id)) selectedCartProductId = null;
        renderCart();
        renderMenuCards();
        setFeedback("Item dihapus dari keranjang.", UiTheme.SUCCESS);
    }

    private void changeCartQuantity(int id, int delta) {
        if (saleInProgress || !cart.containsKey(id)) return;
        int quantity = cart.get(id);
        int updated = quantity + delta;
        if (updated < 1) return;
        Map<String, Object> currentProduct = productById(id);
        int stock = currentProduct == null ? -1 : number(currentProduct.get("stok"));
        if (updated > stock) {
            setFeedback("Kuantitas melebihi stok yang tersedia (" + Math.max(stock, 0) + ").", UiTheme.DANGER);
            return;
        }
        cart.put(id, updated);
        if (currentProduct != null) cartProductSnapshots.put(id, new LinkedHashMap<>(currentProduct));
        selectedCartProductId = id;
        renderCart();
        renderMenuCards();
        setFeedback("Kuantitas diperbarui.", UiTheme.SUCCESS);
    }

    private void refreshCartProductSnapshots() {
        for (Map<String, Object> product : products) {
            int id = number(product.get("idProduk"));
            if (cart.containsKey(id)) cartProductSnapshots.put(id, new LinkedHashMap<>(product));
        }
    }

    private Map<String, Object> cartDisplayProduct(int id) {
        Map<String, Object> current = productById(id);
        return current != null ? current : cartProductSnapshots.get(id);
    }

    private BigDecimal money(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }

    private void submitSale() {
        if (saleInProgress) return;
        if (cart.isEmpty()) {
            showError("Keranjang masih kosong.");
            return;
        }
        boolean pending = "Bayar Belakangan".equals(saleProcess.getSelectedItem());
        String method = pending ? null : String.valueOf(paymentMethod.getSelectedItem());
        if (!pending && "QRIS".equals(method)) {
            String instruction = "Pelanggan harus membayar melalui QRIS statis milik warkop. "
                    + "Kasir wajib memeriksa bukti dan memastikan dana benar-benar diterima. "
                    + "Screenshot bukan verifikasi otomatis. Lanjutkan checkout QRIS?";
            if (!Boolean.TRUE.equals(qrisConfirmation.apply(instruction))) return;
        }

        Map<String, Object> request = buildSaleRequest(!pending, method);
        if (request == null) return;
        setSaleInProgress(true);
        feedback.setText(pending ? "Membuat pesanan tertunda…" : "Menyimpan transaksi…");
        feedback.setForeground(MUTED);
        var operation = pending ? apiClient.buatPenjualanTertunda(request) : apiClient.simpanPenjualan(request);
        operation.whenComplete((response, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                handleSaleFailure(error, pending);
                return;
            }
            completeSale(response, pending, method);
        }));
    }

    private Map<String, Object> buildSaleRequest(boolean includeMethod, String method) {
        List<Map<String, Object>> details = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : cart.entrySet()) {
            int quantity = entry.getValue();
            if (quantity <= 0) {
                showError("Kuantitas produk harus lebih dari nol.");
                return null;
            }
            Map<String, Object> product = productById(entry.getKey());
            if (product == null || !Boolean.TRUE.equals(product.get("aktif"))) {
                showError("Produk sudah tidak tersedia atau nonaktif. Muat ulang produk.");
                return null;
            }
            if (quantity > number(product.get("stok"))) {
                showError("Kuantitas " + product.get("namaProduk") + " melebihi stok yang tersedia.");
                return null;
            }
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("idProduk", entry.getKey());
            detail.put("kuantitas", quantity);
            details.add(detail);
        }
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("idPegawai", apiClient.sessionManager().idPegawai());
        if (includeMethod) request.put("metode", method);
        request.put("detail", details);
        return request;
    }

    private void completeSale(Map<String, Object> response, boolean pending, String method) {
        Object id = response == null ? null : response.get("idPenjualan");
        Object total = response == null ? null : response.get("total");
        BigDecimal finalTotal = total == null ? BigDecimal.ZERO : new BigDecimal(total.toString());
        cart.clear();
        cartProductSnapshots.clear();
        selectedCartProductId = null;
        setSaleInProgress(false);
        renderCart();
        loadProducts();
        successNotifier.accept(successMessage(id, finalTotal, pending, method));
        feedback.setText(pending
                ? "Pesanan #" + id + " menunggu pembayaran."
                : "Transaksi #" + id + " berhasil disimpan.");
        feedback.setForeground(UiTheme.SUCCESS);
    }

    private String successMessage(Object id, BigDecimal total, boolean pending, String method) {
        String prefix = pending ? "WARUNG KOPI BERKAH\nPesanan tertunda berhasil dibuat."
                : "WARUNG KOPI BERKAH\nTransaksi berhasil.";
        String payment = pending ? "Menunggu pembayaran" : "Metode: " + method;
        return prefix + "\nID Penjualan: " + id + "\n" + payment
                + "\nTotal pembayaran: " + currency.format(total);
    }

    private void handleSaleFailure(Throwable error, boolean pending) {
        setSaleInProgress(false);
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException)
                && cause.getCause() != null) cause = cause.getCause();

        if (cause instanceof ApiClient.ApiException apiError) {
            int status = apiError.getStatusCode();
            if (status == 400) {
                setFeedback("Validasi transaksi gagal (HTTP 400): " + apiError.getMessage(), UiTheme.DANGER);
            } else if (status == 403) {
                setFeedback("Anda tidak memiliki akses untuk membuat transaksi (HTTP 403): "
                        + apiError.getMessage(), UiTheme.DANGER);
            } else if (status == 409) {
                setFeedback("Stok atau status pesanan berubah (HTTP 409). Keranjang dipertahankan; "
                        + "periksa Riwayat Transaksi atau Pesanan Belum Dibayar sebelum mencoba lagi. "
                        + apiError.getMessage(), UiTheme.DANGER);
            } else if (status >= 500) {
                setUnknownResult(pending);
            } else {
                setFeedback("Transaksi gagal (HTTP " + status + "): " + apiError.getMessage(), UiTheme.DANGER);
            }
            return;
        }
        setUnknownResult(pending);
    }

    private void setUnknownResult(boolean pending) {
        String destination = pending ? "Pesanan Belum Dibayar" : "Riwayat Transaksi";
        setFeedback("Koneksi terputus dan hasil POST belum diketahui. Keranjang dipertahankan; "
                + "periksa " + destination + " sebelum melakukan tindakan berikutnya. "
                + "Aplikasi tidak mengirim ulang transaksi otomatis.", UiTheme.DANGER);
    }

    private Boolean confirmQrisPayment(String instruction) {
        return JOptionPane.showConfirmDialog(this, instruction, "Konfirmasi Pembayaran QRIS",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private void showSaleSuccess(String message) {
        JOptionPane.showMessageDialog(this, message, "Warung Kopi Berkah • Transaksi", JOptionPane.INFORMATION_MESSAGE);
    }

    private Map<String, Object> productById(int id) {
        for (Map<String, Object> product : products) {
            if (number(product.get("idProduk")) == id) return product;
        }
        return null;
    }

    private void showApiError(String title, Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException) && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause instanceof ApiClient.ApiException apiError
                ? "HTTP " + apiError.getStatusCode() + ": " + apiError.getMessage()
                : cause.getMessage() == null ? cause.toString() : cause.getMessage();
        feedback.setText(title + ": " + message);
        feedback.setForeground(UiTheme.DANGER);
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.ERROR_MESSAGE);
    }

    private void showError(String message) {
        feedback.setText(message);
        feedback.setForeground(UiTheme.DANGER);
        JOptionPane.showMessageDialog(this, message, "Validasi transaksi", JOptionPane.WARNING_MESSAGE);
    }

    private void setFeedback(String message, Color color) {
        feedback.setText(message);
        feedback.setForeground(color);
    }

    private String string(Object value) { return value == null ? "" : value.toString(); }
    private int number(Object value) { return value instanceof Number n ? n.intValue() : Integer.parseInt(value.toString()); }

    /** Gives the catalog 69% on wide windows and keeps the cart card at its natural height. */
    private static final class CashierWorkspaceLayout implements java.awt.LayoutManager2 {
        private static final int GAP = 14;
        private static final int WIDE_BREAKPOINT = 1080;
        @Override public void addLayoutComponent(Component component, Object constraints) { }
        @Override public void addLayoutComponent(String name, Component component) { }
        @Override public void removeLayoutComponent(Component component) { }
        @Override public float getLayoutAlignmentX(Container target) { return 0f; }
        @Override public float getLayoutAlignmentY(Container target) { return 0f; }
        @Override public void invalidateLayout(Container target) { }
        @Override public Dimension maximumLayoutSize(Container target) {
            return new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE);
        }
        @Override public Dimension minimumLayoutSize(Container parent) { return new Dimension(720, 560); }
        @Override public Dimension preferredLayoutSize(Container parent) {
            int width = parent.getWidth() > 0 ? parent.getWidth() : 1280;
            return new Dimension(width, width >= WIDE_BREAKPOINT ? 570 : 1120);
        }
        @Override public void layoutContainer(Container parent) {
            if (parent.getComponentCount() < 2) return;
            int width = Math.max(0, parent.getWidth());
            int height = Math.max(parent.getHeight(), width >= WIDE_BREAKPOINT ? 570 : 0);
            Component catalog = parent.getComponent(0);
            Component cart = parent.getComponent(1);
            if (width >= WIDE_BREAKPOINT) {
                int usable = width - GAP;
                int catalogWidth = Math.max(0, (int) (usable * 0.69));
                int cartHeight = Math.min(height, Math.max(0, cart.getPreferredSize().height));
                catalog.setBounds(0, 0, catalogWidth, height);
                cart.setBounds(catalogWidth + GAP, 0, usable - catalogWidth, cartHeight);
            } else {
                int catalogHeight = Math.max(430, height / 2);
                int cartHeight = Math.max(0, cart.getPreferredSize().height);
                catalog.setBounds(0, 0, width, catalogHeight);
                cart.setBounds(0, catalogHeight + GAP, width, cartHeight);
                parent.setPreferredSize(new Dimension(width, catalogHeight + GAP + cartHeight));
            }
        }
    }

}
