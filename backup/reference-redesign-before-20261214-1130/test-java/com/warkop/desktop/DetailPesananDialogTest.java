package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DetailPesananDialogTest {
    @Test
    void buildsRowsForAllProductsAndFormatsPaymentStatusSafely() {
        Map<String, Object> sale = Map.of(
                "status", "menunggu_pembayaran",
                "detail", List.of(
                        Map.of("idProduk", 2, "namaProduk", "Kopi", "kuantitas", 2,
                                "hargaSatuan", "15000.00", "subtotal", "30000.00"),
                        Map.of("idProduk", 5, "namaProduk", "Roti", "kuantitas", 1,
                                "hargaSatuan", "12000.00", "subtotal", "12000.00")));
        NumberFormat currency = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID"));
        currency.setMaximumFractionDigits(0);

        List<Object[]> rows = DetailPesananDialog.productRows(sale, currency);

        assertEquals(2, rows.size());
        assertEquals(2, rows.get(0)[0]);
        assertEquals("Kopi", rows.get(0)[1]);
        assertEquals("2", rows.get(0)[2]);
        assertTrue(rows.get(0)[3].toString().contains("15.000"));
        assertTrue(rows.get(0)[4].toString().contains("30.000"));
        assertEquals("Belum Dibayar", DetailPesananDialog.paymentStatus(sale));
        assertEquals("Dibatalkan", DetailPesananDialog.paymentStatus(Map.of("status", "dibatalkan")));
    }
}
