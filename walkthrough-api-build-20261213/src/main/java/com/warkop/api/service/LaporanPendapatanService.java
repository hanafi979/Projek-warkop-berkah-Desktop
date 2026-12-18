package com.warkop.api.service;

import com.warkop.api.dto.LaporanPendapatanResponse;
import com.warkop.api.dto.RekapPendapatanHarianResponse;
import com.warkop.api.repository.LaporanPendapatanHarian;
import com.warkop.api.repository.LaporanPendapatanMetrics;
import com.warkop.api.repository.PenjualanRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LaporanPendapatanService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Jakarta");
    private static final int MONEY_SCALE = 2;
    private static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    private final PenjualanRepository repository;

    public LaporanPendapatanService(PenjualanRepository repository) { this.repository = repository; }

    @Transactional(readOnly = true)
    public LaporanPendapatanResponse harian(LocalDate tanggal) {
        LocalDateTime start = tanggal.atStartOfDay();
        LocalDateTime end = tanggal.plusDays(1).atStartOfDay();
        return summary("harian", tanggal, null, null, start, end, List.of());
    }

    @Transactional(readOnly = true)
    public LaporanPendapatanResponse bulanan(int bulan, int tahun) {
        YearMonth month = YearMonth.of(tahun, bulan);
        LocalDateTime start = month.atDay(1).atStartOfDay();
        LocalDateTime end = month.plusMonths(1).atDay(1).atStartOfDay();
        LaporanPendapatanMetrics metrics = repository.aggregateRevenue(start, end);
        List<RekapPendapatanHarianResponse> daily = new ArrayList<>();
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            LocalDate date = month.atDay(day);
            daily.add(new RekapPendapatanHarianResponse(date, 0, BigDecimal.ZERO.setScale(MONEY_SCALE)));
        }
        for (LaporanPendapatanHarian row : repository.aggregateDailyRevenue(start, end)) {
            LocalDate date = row.getTanggal().toLocalDate();
            daily.set(date.getDayOfMonth() - 1, new RekapPendapatanHarianResponse(date,
                    zero(row.getJumlahTransaksi()), money(row.getTotalPendapatan())));
        }
        return response("bulanan", null, bulan, tahun, metrics, daily);
    }

    private LaporanPendapatanResponse summary(String period, LocalDate date, Integer month, Integer year,
            LocalDateTime start, LocalDateTime end, List<RekapPendapatanHarianResponse> daily) {
        return response(period, date, month, year, repository.aggregateRevenue(start, end), daily);
    }

    private LaporanPendapatanResponse response(String period, LocalDate date, Integer month, Integer year,
            LaporanPendapatanMetrics metrics, List<RekapPendapatanHarianResponse> daily) {
        long count = zero(metrics.getJumlahTransaksi());
        BigDecimal total = money(metrics.getTotalPendapatan());
        BigDecimal average = count == 0 ? BigDecimal.ZERO.setScale(MONEY_SCALE)
                : zero(metrics.getRataRataTransaksi()).setScale(MONEY_SCALE, ROUNDING);
        return new LaporanPendapatanResponse(period, date, month, year, count, total,
                money(metrics.getTotalTunai()), money(metrics.getTotalQris()), average, daily);
    }

    private long zero(Long value) { return value == null ? 0 : value; }
    private BigDecimal zero(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
    private BigDecimal money(BigDecimal value) { return zero(value).setScale(MONEY_SCALE, ROUNDING); }
}
