package com.warkop.desktop;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Formats product names from a sale's detail_penjualan response without duplicates. */
final class OrderNames {
    private OrderNames() { }

    static String fromSale(Map<?, ?> sale) {
        if (sale == null || !(sale.get("detail") instanceof List<?> details)) return "-";
        Map<String, String> names = new LinkedHashMap<>();
        for (Object detail : details) {
            if (!(detail instanceof Map<?, ?> item)) continue;
            Object rawName = item.get("namaProduk");
            if (rawName == null) continue;
            String name = rawName.toString().trim();
            if (name.isEmpty()) continue;
            names.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
        }
        return names.isEmpty() ? "-" : String.join(", ", names.values());
    }
}
