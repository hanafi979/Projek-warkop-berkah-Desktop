package com.warkop.desktop;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Typed Desktop representation of the backend LaporanPendapatanResponse DTO. */
public record LaporanPendapatanResponse(String periode, LocalDate tanggal, Integer bulan, Integer tahun,
        long jumlahTransaksi, BigDecimal totalPendapatan, BigDecimal totalTunai, BigDecimal totalQris,
        BigDecimal rataRataTransaksi, List<RekapPendapatanHarianResponse> rekapHarian) {

    static LaporanPendapatanResponse fromMap(Map<String, Object> values) {
        Object dailyValue = values.get("rekapHarian");
        List<RekapPendapatanHarianResponse> daily = null;
        if (dailyValue instanceof List<?> list) {
            daily = new ArrayList<>();
            for (Object item : list) {
                if (!(item instanceof Map<?, ?> map)) {
                    throw new IllegalArgumentException("Format item rekap harian dari API tidak valid.");
                }
                daily.add(RekapPendapatanHarianResponse.fromMap(map));
            }
            daily = List.copyOf(daily);
        } else if (dailyValue != null) {
            throw new IllegalArgumentException("Format rekap harian dari API tidak valid.");
        }
        return new LaporanPendapatanResponse(string(values.get("periode")), date(values.get("tanggal")),
                integer(values.get("bulan")), integer(values.get("tahun")),
                number(values.get("jumlahTransaksi")), decimal(values.get("totalPendapatan")),
                decimal(values.get("totalTunai")), decimal(values.get("totalQris")),
                decimal(values.get("rataRataTransaksi")), daily);
    }

    private static String string(Object value) { return value == null ? null : value.toString(); }
    private static LocalDate date(Object value) { return value == null ? null : LocalDate.parse(value.toString()); }
    private static Integer integer(Object value) { return value == null ? null : new BigDecimal(value.toString()).intValueExact(); }
    private static long number(Object value) { return value == null ? 0 : new BigDecimal(value.toString()).longValueExact(); }
    private static BigDecimal decimal(Object value) { return value == null ? null : new BigDecimal(value.toString()); }
}
