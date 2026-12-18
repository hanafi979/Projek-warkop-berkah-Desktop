package com.warkop.desktop;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

/** Shared modal view for products contained in a sale. */
final class DetailPesananDialog {
    private static final Locale ID = Locale.forLanguageTag("id-ID");
    private static final DateTimeFormatter INPUT_DATE = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", ID);

    private DetailPesananDialog() { }

    static void show(java.awt.Component parent, Map<String, Object> sale) {
        NumberFormat currency = NumberFormat.getCurrencyInstance(ID);
        currency.setMaximumFractionDigits(0);
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent),
                "Warung Kopi Berkah • Pesanan #" + value(sale.get("idPenjualan")), JDialog.ModalityType.APPLICATION_MODAL);
        UiTheme.styleDialog(dialog);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setLayout(new BorderLayout(0, 12));

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBackground(UiTheme.BACKGROUND);
        content.setBorder(BorderFactory.createEmptyBorder(18, 20, 12, 20));
        JPanel info = new JPanel(new GridLayout(0, 2, 12, 8));
        info.setOpaque(false);
        addInfo(info, "ID Penjualan", sale.get("idPenjualan"));
        addInfo(info, "Tanggal Penjualan", formatDate(sale.get("tanggalPenjualan")));
        addInfo(info, "Nama Pegawai/Kasir", sale.get("namaPegawai"));
        addInfo(info, "Status Pembayaran", paymentStatus(sale));
        addInfo(info, "Total Transaksi", money(currency, sale.get("total")));

        Object paymentValue = sale.get("pembayaran");
        if (paymentValue instanceof Map<?, ?> payment) {
            addInfo(info, "ID Pembayaran", payment.get("idPembayaran"));
            addInfo(info, "Metode Pembayaran", payment.get("metode"));
            addInfo(info, "Jumlah Bayar", money(currency, payment.get("jumlahBayar")));
            addInfo(info, "Tanggal Pembayaran", formatDate(payment.get("tanggalPembayaran")));
        } else {
            addInfo(info, "Metode Pembayaran", paymentStatus(sale));
        }

        JLabel productsTitle = new JLabel("Produk dalam Pesanan");
        UiTheme.styleSectionTitle(productsTitle);
        DefaultTableModel model = new DefaultTableModel(
                new Object[]{"ID Produk", "Nama Produk", "Jumlah", "Harga Satuan", "Subtotal"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        for (Object[] row : productRows(sale, currency)) model.addRow(row);
        JTable table = new JTable(model);
        UiTheme.styleTable(table);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        scroll.setPreferredSize(new Dimension(560, 220));

        JPanel products = new JPanel(new BorderLayout(0, 8));
        products.setOpaque(false);
        products.add(productsTitle, BorderLayout.NORTH);
        products.add(scroll, BorderLayout.CENTER);
        content.add(info, BorderLayout.NORTH);
        content.add(products, BorderLayout.CENTER);

        JButton close = UiTheme.button("Tutup", Color.WHITE, UiTheme.TEXT);
        close.addActionListener(event -> dialog.dispose());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actions.add(close);
        JScrollPane contentScroll = new JScrollPane(content);
        contentScroll.setBorder(BorderFactory.createEmptyBorder());
        contentScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        contentScroll.getVerticalScrollBar().setUnitIncrement(18);
        contentScroll.setPreferredSize(new Dimension(640, 440));
        dialog.add(contentScroll, BorderLayout.CENTER);
        dialog.add(actions, BorderLayout.SOUTH);
        UiTheme.fitDialogToScreen(dialog, parent);
        dialog.setVisible(true);
    }

    static List<Object[]> productRows(Map<String, Object> sale, NumberFormat currency) {
        Object value = sale.get("detail");
        if (!(value instanceof List<?> details)) return List.of();
        List<Object[]> rows = new ArrayList<>();
        for (Object detail : details) {
            if (!(detail instanceof Map<?, ?> item)) continue;
            rows.add(new Object[]{item.get("idProduk"), display(item.get("namaProduk")),
                display(item.get("kuantitas")), money(currency, item.get("hargaSatuan")),
                money(currency, item.get("subtotal"))});
        }
        return List.copyOf(rows);
    }

    static String paymentStatus(Map<String, Object> sale) {
        String status = value(sale.get("status"));
        return switch (status.toLowerCase(Locale.ROOT)) {
            case "selesai" -> "Lunas";
            case "menunggu_pembayaran" -> "Belum Dibayar";
            case "dibatalkan" -> "Dibatalkan";
            default -> status.isBlank() ? "-" : status;
        };
    }

    private static void addInfo(JPanel panel, String title, Object value) {
        JLabel name = new JLabel(title);
        name.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        name.setForeground(UiTheme.MUTED);
        JLabel content = new JLabel(display(value), SwingConstants.LEFT);
        content.setFont(new Font("Segoe UI", Font.BOLD, 13));
        content.setForeground(UiTheme.TEXT);
        panel.add(name);
        panel.add(content);
    }

    private static String formatDate(Object value) {
        if (value == null) return "-";
        try {
            return LocalDateTime.parse(value.toString(), INPUT_DATE).format(DISPLAY_DATE);
        } catch (DateTimeParseException ignored) {
            return value.toString();
        }
    }

    private static String money(NumberFormat currency, Object value) {
        if (value == null) return "-";
        return currency.format(new BigDecimal(value.toString()));
    }

    private static String display(Object value) { return value == null ? "-" : value.toString(); }
    private static String value(Object value) { return value == null ? "" : value.toString(); }
}
