package com.warkop.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.Pembayaran;
import com.warkop.api.entity.Penjualan;
import com.warkop.api.dto.LaporanPendapatanResponse;
import com.warkop.api.dto.RekapPendapatanHarianResponse;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.PembayaranRepository;
import com.warkop.api.repository.PenjualanRepository;
import com.warkop.api.service.JwtTokenService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Report endpoint integration tests using isolated, committed MariaDB fixtures. */
@SpringBootTest
@AutoConfigureMockMvc
class LaporanPendapatanIntegrationTest {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Jakarta");
    private static final byte[] TEST_SECRET = new byte[32];
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    @DynamicPropertySource
    static void testJwtKey(DynamicPropertyRegistry registry) {
        registry.add("JWT_SECRET_BASE64", () -> Base64.getEncoder().encodeToString(TEST_SECRET));
    }

    @Autowired private Environment environment;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private PegawaiRepository pegawaiRepository;
    @Autowired private PenjualanRepository penjualanRepository;
    @Autowired private PembayaranRepository pembayaranRepository;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private LaporanPendapatanService laporanPendapatanService;
    @Autowired private MockMvc mvc;

    private TransactionTemplate tx;
    private Fixture fixture;
    private String adminToken;
    private String cashierToken;
    private ReportMetrics dailyBaseline;
    private ReportMetrics nextDayBaseline;
    private LaporanPendapatanResponse monthlyBaseline;

    @BeforeEach
    void createCommittedFixtures() {
        assertTrue(environment.getProperty("spring.datasource.url", "")
                .contains("/sistem_informasi_warkop_test"),
                "report integration test must use the dedicated test database");
        assertEquals("sistem_informasi_warkop_test",
                jdbc.queryForObject("SELECT DATABASE()", String.class));
        assertEquals("none", environment.getProperty("spring.jpa.hibernate.ddl-auto"));

        dailyBaseline = metrics(laporanPendapatanService.harian(LocalDate.of(2026, 12, 10)));
        nextDayBaseline = metrics(laporanPendapatanService.harian(LocalDate.of(2026, 12, 11)));
        monthlyBaseline = laporanPendapatanService.bulanan(12, 2026);

        tx = new TransactionTemplate(transactionManager);
        fixture = tx.execute(status -> {
            String unique = UUID.randomUUID().toString().replace("-", "");
            Pegawai admin = employee("admin", "laporan_admin_" + unique);
            Pegawai cashier = employee("kasir", "laporan_kasir_" + unique);
            admin = pegawaiRepository.saveAndFlush(admin);
            cashier = pegawaiRepository.saveAndFlush(cashier);
            createPayment(admin, at(LocalDate.of(2026, 12, 9), LocalTime.of(23, 0)),
                    at(LocalDate.of(2026, 12, 10), LocalTime.MIDNIGHT), "Tunai", "100.00", "selesai");
            createPayment(admin, at(LocalDate.of(2026, 12, 11), LocalTime.NOON),
                    at(LocalDate.of(2026, 12, 10), LocalTime.of(23, 59, 59)), "QRIS", "200.00", "selesai");
            createPayment(admin, at(LocalDate.of(2026, 12, 10), LocalTime.NOON),
                    at(LocalDate.of(2026, 12, 11), LocalTime.MIDNIGHT), "Tunai", "30.00", "selesai");
            createPayment(admin, at(LocalDate.of(2026, 12, 10), LocalTime.NOON),
                    at(LocalDate.of(2026, 12, 10), LocalTime.NOON), "QRIS", "400.00", "menunggu_pembayaran");
            createPayment(admin, at(LocalDate.of(2026, 12, 10), LocalTime.NOON),
                    at(LocalDate.of(2026, 12, 10), LocalTime.of(13, 0)), "Tunai", "500.00", "dibatalkan");
            createPayment(admin, at(LocalDate.of(2026, 12, 10), LocalTime.NOON),
                    at(LocalDate.of(2026, 12, 9), LocalTime.of(23, 59, 59)), "Tunai", "600.00", "selesai");
            createPayment(admin, at(LocalDate.of(2026, 12, 1), LocalTime.MIDNIGHT),
                    at(LocalDate.of(2026, 12, 1), LocalTime.MIDNIGHT), "Tunai", "40.00", "selesai");
            createPayment(admin, at(LocalDate.of(2026, 12, 31), LocalTime.NOON),
                    at(LocalDate.of(2026, 12, 31), LocalTime.of(23, 59, 59)), "QRIS", "60.00", "selesai");
            createPayment(admin, at(LocalDate.of(2026, 12, 31), LocalTime.NOON),
                    at(LocalDate.of(2027, 1, 1), LocalTime.MIDNIGHT), "Tunai", "70.00", "selesai");
            return new Fixture(admin.getIdPegawai(), cashier.getIdPegawai());
        });
        adminToken = jwtTokenService.createAccessToken(fixture.adminId(), "admin", new byte[16]);
        cashierToken = jwtTokenService.createAccessToken(fixture.cashierId(), "kasir", new byte[16]);
    }

    @AfterEach
    void cleanupFixtureRows() {
        if (fixture == null || tx == null) return;
        tx.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM pembayaran WHERE id_penjualan IN "
                    + "(SELECT id_penjualan FROM penjualan WHERE id_pegawai IN (?, ?))",
                    fixture.adminId(), fixture.cashierId());
            jdbc.update("DELETE FROM penjualan WHERE id_pegawai IN (?, ?)",
                    fixture.adminId(), fixture.cashierId());
            jdbc.update("DELETE FROM pegawai WHERE id_pegawai IN (?, ?)",
                    fixture.adminId(), fixture.cashierId());
        });
    }

    @Test
    void dailyReportUsesPaymentDatePaidStatusMethodTotalsAndHalfOpenBounds() throws Exception {
        MvcResult result = mvc.perform(get("/api/laporan/pendapatan/harian")
                .param("tanggal", "2026-12-10")
                .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periode").value("harian"))
                .andExpect(jsonPath("$.tanggal").value("2026-12-10"))
                .andReturn();
        assertMetricsAfterFixture(dailyBaseline, metrics(json(result)), 2,
                new BigDecimal("300.00"), new BigDecimal("100.00"), new BigDecimal("200.00"));

        MvcResult nextDayResult = mvc.perform(get("/api/laporan/pendapatan/harian")
                .param("tanggal", "2026-12-11")
                .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertMetricsAfterFixture(nextDayBaseline, metrics(json(nextDayResult)), 1,
                new BigDecimal("30.00"), new BigDecimal("30.00"), BigDecimal.ZERO);
    }

    @Test
    void monthlyReportIncludesMonthStartExcludesNextMonthAndReturnsEveryDay() throws Exception {
        MvcResult result = mvc.perform(get("/api/laporan/pendapatan/bulanan")
                .param("bulan", "12").param("tahun", "2026")
                .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periode").value("bulanan"))
                .andExpect(jsonPath("$.bulan").value(12))
                .andExpect(jsonPath("$.tahun").value(2026))
                .andExpect(jsonPath("$.rekapHarian.length()").value(31))
                .andReturn();

        JsonNode report = json(result);
        assertMetricsAfterFixture(metrics(monthlyBaseline), metrics(report), 6,
                new BigDecimal("1030.00"), new BigDecimal("770.00"), new BigDecimal("260.00"));

        JsonNode daily = report.get("rekapHarian");
        Map<Integer, DailyDelta> fixtureByDay = Map.of(
                1, new DailyDelta(1, new BigDecimal("40.00")),
                9, new DailyDelta(1, new BigDecimal("600.00")),
                10, new DailyDelta(2, new BigDecimal("300.00")),
                11, new DailyDelta(1, new BigDecimal("30.00")),
                31, new DailyDelta(1, new BigDecimal("60.00")));
        for (int day = 1; day <= 31; day++) {
            JsonNode actualDay = daily.get(day - 1);
            RekapPendapatanHarianResponse baselineDay = monthlyBaseline.rekapHarian().get(day - 1);
            DailyDelta delta = fixtureByDay.getOrDefault(day, new DailyDelta(0, BigDecimal.ZERO));
            assertEquals(LocalDate.of(2026, 12, day).toString(), actualDay.get("tanggal").asText());
            assertEquals(baselineDay.jumlahTransaksi() + delta.jumlahTransaksi(),
                    actualDay.get("jumlahTransaksi").asLong());
            assertMoney(baselineDay.totalPendapatan().add(delta.totalPendapatan()),
                    actualDay.get("totalPendapatan").decimalValue());
        }
    }

    @Test
    void emptyDailyAndMonthlyPeriodsReturnZeroValues() throws Exception {
        mvc.perform(get("/api/laporan/pendapatan/harian").param("tanggal", "2026-12-12")
                .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jumlahTransaksi").value(0))
                .andExpect(jsonPath("$.totalPendapatan").value(0.00))
                .andExpect(jsonPath("$.totalTunai").value(0.00))
                .andExpect(jsonPath("$.totalQris").value(0.00))
                .andExpect(jsonPath("$.rataRataTransaksi").value(0.00));

        MvcResult result = mvc.perform(get("/api/laporan/pendapatan/bulanan")
                .param("bulan", "2").param("tahun", "2027")
                .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jumlahTransaksi").value(0))
                .andExpect(jsonPath("$.totalPendapatan").value(0.00))
                .andExpect(jsonPath("$.totalTunai").value(0.00))
                .andExpect(jsonPath("$.totalQris").value(0.00))
                .andExpect(jsonPath("$.rataRataTransaksi").value(0.00))
                .andExpect(jsonPath("$.rekapHarian.length()").value(28))
                .andReturn();
        JsonNode daily = JSON_MAPPER.readTree(result.getResponse().getContentAsString()).get("rekapHarian");
        for (JsonNode day : daily) {
            assertEquals(0, day.get("jumlahTransaksi").asInt());
            assertMoney("0.00", day.get("totalPendapatan").decimalValue());
        }
    }

    @Test
    void reportEndpointsRequireAdminRole() throws Exception {
        for (String path : new String[]{
                "/api/laporan/pendapatan/harian?tanggal=2026-12-10",
                "/api/laporan/pendapatan/bulanan?bulan=12&tahun=2026"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", bearer(cashierToken)))
                    .andExpect(status().isForbidden());
            mvc.perform(get(path).header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void invalidDateMonthAndYearReturnBadRequest() throws Exception {
        mvc.perform(get("/api/laporan/pendapatan/harian").param("tanggal", "2026-13-10")
                .header("Authorization", bearer(adminToken))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/laporan/pendapatan/harian").param("tanggal", "10-12-2026")
                .header("Authorization", bearer(adminToken))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/laporan/pendapatan/bulanan").param("bulan", "13").param("tahun", "2026")
                .header("Authorization", bearer(adminToken))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/laporan/pendapatan/bulanan").param("bulan", "0").param("tahun", "2026")
                .header("Authorization", bearer(adminToken))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/laporan/pendapatan/bulanan").param("bulan", "12")
                .param("tahun", "2147483647").header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest());
    }

    private Pegawai employee(String role, String username) {
        Pegawai employee = new Pegawai();
        employee.setNamaPegawai("Laporan Integration Fixture");
        employee.setUsername(username);
        employee.setPasswordHash("test-fixture-hash-not-used");
        employee.setPeran(role);
        employee.setAktif(true);
        return employee;
    }

    private void createPayment(Pegawai employee, LocalDateTime soldAt, LocalDateTime paidAt,
            String method, String amount, String saleStatus) {
        Penjualan sale = new Penjualan();
        sale.setPegawai(employee);
        sale.setTanggalPenjualan(soldAt);
        sale.setTotal(new BigDecimal(amount));
        sale.setStatus(saleStatus);
        sale = penjualanRepository.saveAndFlush(sale);
        Pembayaran payment = new Pembayaran();
        payment.setPenjualan(sale);
        payment.setTanggalPembayaran(paidAt);
        payment.setMetode(method);
        payment.setJumlahBayar(new BigDecimal(amount));
        pembayaranRepository.saveAndFlush(payment);
    }

    private LocalDateTime at(LocalDate date, LocalTime time) {
        return ZonedDateTime.of(date, time, BUSINESS_ZONE).toLocalDateTime();
    }

    private String bearer(String token) { return "Bearer " + token; }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private void assertMoney(BigDecimal expected, BigDecimal actual) {
        assertEquals(0, expected.compareTo(actual));
    }

    private JsonNode json(MvcResult result) throws Exception {
        return JSON_MAPPER.readTree(result.getResponse().getContentAsString());
    }

    private ReportMetrics metrics(LaporanPendapatanResponse report) {
        return new ReportMetrics(report.jumlahTransaksi(), report.totalPendapatan(), report.totalTunai(),
                report.totalQris(), report.rataRataTransaksi());
    }

    private ReportMetrics metrics(JsonNode report) {
        return new ReportMetrics(report.get("jumlahTransaksi").asLong(),
                report.get("totalPendapatan").decimalValue(), report.get("totalTunai").decimalValue(),
                report.get("totalQris").decimalValue(), report.get("rataRataTransaksi").decimalValue());
    }

    private void assertMetricsAfterFixture(ReportMetrics baseline, ReportMetrics actual, long addedCount,
            BigDecimal addedTotal, BigDecimal addedCash, BigDecimal addedQris) {
        long expectedCount = baseline.jumlahTransaksi() + addedCount;
        BigDecimal expectedTotal = baseline.totalPendapatan().add(addedTotal);
        assertEquals(expectedCount, actual.jumlahTransaksi());
        assertMoney(expectedTotal, actual.totalPendapatan());
        assertMoney(baseline.totalTunai().add(addedCash), actual.totalTunai());
        assertMoney(baseline.totalQris().add(addedQris), actual.totalQris());
        BigDecimal expectedAverage = expectedCount == 0 ? new BigDecimal("0.00")
                : expectedTotal.divide(BigDecimal.valueOf(expectedCount), 2, java.math.RoundingMode.HALF_UP);
        assertMoney(expectedAverage, actual.rataRataTransaksi());
    }

    private record Fixture(Integer adminId, Integer cashierId) { }
    private record ReportMetrics(long jumlahTransaksi, BigDecimal totalPendapatan, BigDecimal totalTunai,
            BigDecimal totalQris, BigDecimal rataRataTransaksi) { }
    private record DailyDelta(long jumlahTransaksi, BigDecimal totalPendapatan) { }
}
