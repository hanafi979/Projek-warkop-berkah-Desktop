package com.warkop.api.repository;

import java.math.BigDecimal;

/** Aggregate projection for dashboard transaction count and completed revenue. */
public interface PenjualanDashboardMetrics {

    Long getTotalTransaksi();

    BigDecimal getTotalPendapatan();
}
