package com.warkop.desktop;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/** Typed Desktop representation of a backend daily revenue recap item. */
public record RekapPendapatanHarianResponse(LocalDate tanggal, long jumlahTransaksi,
        BigDecimal totalPendapatan) {

    static RekapPendapatanHarianResponse fromMap(Map<?, ?> values) {
        Object date = values.get("tanggal");
        Object count = values.get("jumlahTransaksi");
        Object total = values.get("totalPendapatan");
        return new RekapPendapatanHarianResponse(
                date == null ? null : LocalDate.parse(date.toString()),
                count == null ? 0 : new BigDecimal(count.toString()).longValueExact(),
                total == null ? null : new BigDecimal(total.toString()));
    }
}
