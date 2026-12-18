package com.warkop.api.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.warkop.api.entity.Kategori;
import com.warkop.api.entity.Pegawai;
import com.warkop.api.entity.Produk;
import com.warkop.api.entity.RefreshTokenRecord;
import com.warkop.api.repository.KategoriRepository;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.ProdukRepository;
import com.warkop.api.repository.RefreshTokenRepository;
import com.warkop.api.service.JwtTokenService;
import io.jsonwebtoken.Jwts;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/** Exercises the real servlet security chain against the configured MariaDB. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "JWT_SECRET_BASE64=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
class SecurityRbacIntegrationTest {
    private static final byte[] TEST_SECRET = new byte[32];

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private PegawaiRepository pegawaiRepository;
    @Autowired private KategoriRepository kategoriRepository;
    @Autowired private ProdukRepository produkRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Pegawai admin;
    private Pegawai kasir;
    private Kategori kategori;
    private Produk produk;
    private String adminToken;
    private String kasirToken;

    @BeforeEach
    void createFixtures() {
        admin = pegawaiRepository.saveAndFlush(employee("admin"));
        kasir = pegawaiRepository.saveAndFlush(employee("kasir"));
        kategori = new Kategori();
        kategori.setNamaKategori("rbac-kategori-" + UUID.randomUUID());
        kategori = kategoriRepository.saveAndFlush(kategori);
        produk = product(kategori, "rbac-produk-" + UUID.randomUUID());
        produk = produkRepository.saveAndFlush(produk);
        adminToken = jwtTokenService.createAccessToken(admin.getIdPegawai(), "admin", randomSid());
        kasirToken = jwtTokenService.createAccessToken(kasir.getIdPegawai(), "kasir", randomSid());
    }

    @Test
    void anonymousProtectedRequestsReceive401() throws Exception {
        mvc.perform(get("/api/dashboard/summary")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/pegawai").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/produk").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/penjualan").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/penjualan/tertunda").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/penjualan/987654321/pembayaran").contentType("application/json")
                .content("{\"metode\":\"Tunai\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/penjualan/987654321/pembatalan")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout")).andExpect(status().isUnauthorized());
    }

    @Test
    void healthLoginAndRefreshRemainPublic() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(post("/api/auth/login").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanReadAndPerformProductCrud() throws Exception {
        String name = "rbac-create-" + UUID.randomUUID();
        String request = productJson(kategori.getIdKategori(), name, 8);
        mvc.perform(post("/api/produk").header("Authorization", bearer(adminToken))
                .contentType("application/json").content(request))
                .andExpect(status().isCreated());
        Integer id = jdbcTemplate.queryForObject(
                "SELECT id_produk FROM produk WHERE nama_produk = ?", Integer.class, name);
        mvc.perform(get("/api/produk").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/produk/{id}", id).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mvc.perform(put("/api/produk/{id}", id).header("Authorization", bearer(adminToken))
                .contentType("application/json")
                .content(productJson(kategori.getIdKategori(), name + "-ubah", 9)))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/produk/{id}", id).header("Authorization", bearer(adminToken)))
                .andExpect(status().isNoContent());
        mvc.perform(patch("/api/produk/{id}", id).header("Authorization", bearer(adminToken))
                .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cashierCanReadProductsButCannotWriteThem() throws Exception {
        mvc.perform(get("/api/produk").header("Authorization", bearer(kasirToken)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/produk/{id}", produk.getIdProduk()).header("Authorization", bearer(kasirToken)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/produk/cari").param("nama", "rbac")
                .header("Authorization", bearer(kasirToken))).andExpect(status().isOk());
        mvc.perform(get("/api/produk/aktif").header("Authorization", bearer(kasirToken)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/produk/kategori/{idKategori}", kategori.getIdKategori())
                .header("Authorization", bearer(kasirToken))).andExpect(status().isOk());
        String body = productJson(kategori.getIdKategori(), "blocked-" + UUID.randomUUID(), 3);
        mvc.perform(post("/api/produk").header("Authorization", bearer(kasirToken))
                .contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(put("/api/produk/{id}", produk.getIdProduk()).header("Authorization", bearer(kasirToken))
                .contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/produk/{id}", produk.getIdProduk())
                .header("Authorization", bearer(kasirToken))).andExpect(status().isForbidden());
    }

    @Test
    void cashierIsForbiddenFromEveryEmployeeEndpoint() throws Exception {
        String body = "{\"namaPegawai\":\"Blocked\",\"username\":\"blocked\",\"password\":\"secret\",\"peran\":\"admin\",\"aktif\":true}";
        mvc.perform(get("/api/pegawai").header("Authorization", bearer(kasirToken))).andExpect(status().isForbidden());
        mvc.perform(get("/api/pegawai/{id}", admin.getIdPegawai()).header("Authorization", bearer(kasirToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/pegawai/aktif").header("Authorization", bearer(kasirToken))).andExpect(status().isForbidden());
        mvc.perform(get("/api/pegawai/peran/admin").header("Authorization", bearer(kasirToken)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/pegawai").header("Authorization", bearer(kasirToken))
                .contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(put("/api/pegawai/{id}", admin.getIdPegawai()).header("Authorization", bearer(kasirToken))
                .contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/pegawai/{id}", admin.getIdPegawai()).header("Authorization", bearer(kasirToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanCreateEmployeeWithPbkdf2HashAndNoPasswordInResponse() throws Exception {
        String name = "RBAC Pegawai " + UUID.randomUUID();
        String username = "rbac-pegawai-" + UUID.randomUUID();
        String password = "Test-" + UUID.randomUUID() + "!";
        String body = employeeJson(name, username, password, "kasir", true);

        mvc.perform(post("/api/pegawai").header("Authorization", bearer(adminToken))
                .contentType("application/json").content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.namaPegawai").value(name))
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.peran").value("kasir"))
                .andExpect(jsonPath("$.aktif").value(true))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.password_hash").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        Pegawai created = pegawaiRepository.findByUsername(username).orElseThrow();
        String storedHash = created.getPasswordHash();
        assertNotNull(storedHash);
        assertNotEquals(password, storedHash);
        String[] parts = storedHash.split("\\$", -1);
        assertEquals(4, parts.length);
        assertEquals("pbkdf2", parts[0]);
        assertEquals("210000", parts[1]);
        assertEquals(16, Base64.getDecoder().decode(parts[2]).length);
        assertEquals(32, Base64.getDecoder().decode(parts[3]).length);
    }

    @Test
    void cashierCannotCreateEmployee() throws Exception {
        String username = "rbac-blocked-" + UUID.randomUUID();
        String body = employeeJson("Blocked " + UUID.randomUUID(), username,
                "Test-" + UUID.randomUUID() + "!", "admin", true);

        mvc.perform(post("/api/pegawai").header("Authorization", bearer(kasirToken))
                .contentType("application/json").content(body))
                .andExpect(status().isForbidden());

        assertFalse(pegawaiRepository.existsByUsername(username));
    }

    @Test
    void duplicateEmployeeUsernameReturnsConflict() throws Exception {
        String name = "RBAC Duplikat " + UUID.randomUUID();
        String username = "rbac-dup-" + UUID.randomUUID();
        String body = employeeJson(name, username, "Test-" + UUID.randomUUID() + "!",
                "kasir", true);

        mvc.perform(post("/api/pegawai").header("Authorization", bearer(adminToken))
                .contentType("application/json").content(body))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/pegawai").header("Authorization", bearer(adminToken))
                .contentType("application/json").content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void adminAndCashierCanReadDashboardAndTransactionHistory() throws Exception {
        for (String token : new String[]{adminToken, kasirToken}) {
            mvc.perform(get("/api/dashboard/summary").header("Authorization", bearer(token)))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/kategori").header("Authorization", bearer(token)))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/kategori/{id}", kategori.getIdKategori())
                    .header("Authorization", bearer(token))).andExpect(status().isOk());
            mvc.perform(get("/api/penjualan").header("Authorization", bearer(token)))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/penjualan/{id}", 987654321L).header("Authorization", bearer(token)))
                    .andExpect(status().isNotFound());
        }
        mvc.perform(post("/api/kategori").header("Authorization", bearer(kasirToken))
                .contentType("application/json").content("{\"namaKategori\":\"blocked\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/kategori/{id}", kategori.getIdKategori())
                .header("Authorization", bearer(kasirToken)).contentType("application/json")
                .content("{\"namaKategori\":\"blocked\"}")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/kategori/{id}", kategori.getIdKategori())
                .header("Authorization", bearer(kasirToken))).andExpect(status().isForbidden());
        mvc.perform(patch("/api/kategori/{id}", kategori.getIdKategori())
                .header("Authorization", bearer(adminToken)).contentType("application/json")
                .content("{}")).andExpect(status().isForbidden());
    }

    @Test
    void adminAndCashierCanCheckoutAndBodyEmployeeIdCannotSpoofActor() throws Exception {
        checkoutAndAssertActor(admin, kasir.getIdPegawai(), adminToken);
        checkoutAndAssertActor(kasir, admin.getIdPegawai(), kasirToken);
    }

    @Test
    void adminAndCashierCanCreateListConfirmAndCancelDeferredOrders() throws Exception {
        String pendingBody = saleJson(admin.getIdPegawai(), produk.getIdProduk());
        MvcResult cashierPending = mvc.perform(post("/api/penjualan/tertunda")
                .header("Authorization", bearer(kasirToken))
                .contentType("application/json").content(pendingBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("menunggu_pembayaran"))
                .andExpect(jsonPath("$.pembayaran").doesNotExist())
                .andReturn();
        long cashierSaleId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(cashierPending.getResponse().getContentAsString())
                .get("idPenjualan").asLong();

        mvc.perform(get("/api/penjualan/menunggu-pembayaran")
                .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.idPenjualan == " + cashierSaleId + ")]").exists());
        mvc.perform(get("/api/penjualan/menunggu-pembayaran")
                .header("Authorization", bearer(kasirToken))).andExpect(status().isOk());
        mvc.perform(post("/api/penjualan/{id}/pembayaran", cashierSaleId)
                .header("Authorization", bearer(adminToken)).contentType("application/json")
                .content("{\"metode\":\"QRIS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("selesai"))
                .andExpect(jsonPath("$.pembayaran.metode").value("QRIS"));

        MvcResult adminPending = mvc.perform(post("/api/penjualan/tertunda")
                .header("Authorization", bearer(adminToken))
                .contentType("application/json").content(pendingBody))
                .andExpect(status().isCreated()).andReturn();
        long adminSaleId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(adminPending.getResponse().getContentAsString())
                .get("idPenjualan").asLong();
        mvc.perform(post("/api/penjualan/{id}/pembatalan", adminSaleId)
                .header("Authorization", bearer(kasirToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("dibatalkan"));

        MvcResult cashierConfirmTarget = mvc.perform(post("/api/penjualan/tertunda")
                .header("Authorization", bearer(adminToken))
                .contentType("application/json").content(pendingBody))
                .andExpect(status().isCreated()).andReturn();
        long cashierConfirmId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(cashierConfirmTarget.getResponse().getContentAsString())
                .get("idPenjualan").asLong();
        mvc.perform(post("/api/penjualan/{id}/pembayaran", cashierConfirmId)
                .header("Authorization", bearer(kasirToken)).contentType("application/json")
                .content("{\"metode\":\"Tunai\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("selesai"));
    }

    @Test
    void inactiveOrUnknownPrincipalCannotCheckout() throws Exception {
        Pegawai inactive = employee("kasir");
        inactive.setAktif(false);
        inactive = pegawaiRepository.saveAndFlush(inactive);
        String inactiveToken = jwtTokenService.createAccessToken(inactive.getIdPegawai(), "kasir", randomSid());
        mvc.perform(post("/api/penjualan").header("Authorization", bearer(inactiveToken))
                .contentType("application/json")
                .content(saleJson(kasir.getIdPegawai(), produk.getIdProduk())))
                .andExpect(status().isBadRequest());

        String missingEmployeeToken = jwtTokenService.createAccessToken(2000000000, "kasir", randomSid());
        mvc.perform(post("/api/penjualan").header("Authorization", bearer(missingEmployeeToken))
                .contentType("application/json")
                .content(saleJson(kasir.getIdPegawai(), produk.getIdProduk())))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidSignatureExpiredAndMalformedClaimTokensReceive401() throws Exception {
        String invalidSignature = signedToken(admin.getIdPegawai(), "admin", randomSid(),
                Instant.now(), new byte[]{1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        String expired = signedToken(admin.getIdPegawai(), "admin", randomSid(),
                Instant.parse("2020-01-01T00:00:00Z"), TEST_SECRET);
        String malformedRole = signedToken(admin.getIdPegawai(), "superadmin", randomSid(),
                Instant.now(), TEST_SECRET);
        String malformedSid = Jwts.builder().subject(admin.getIdPegawai().toString())
                .claim("idPegawai", admin.getIdPegawai()).claim("role", "admin")
                .claim("sid", "bad-sid").issuedAt(java.util.Date.from(Instant.now()))
                .expiration(java.util.Date.from(Instant.now().plusSeconds(900)))
                .issuer(JwtTokenService.ISSUER).audience().add(JwtTokenService.AUDIENCE).and()
                .signWith(new SecretKeySpec(TEST_SECRET, "HmacSHA256"), Jwts.SIG.HS256).compact();
        for (String token : new String[]{invalidSignature, expired, malformedRole, malformedSid}) {
            mvc.perform(get("/api/dashboard/summary").header("Authorization", bearer(token)))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void logoutUsesAuthenticatedSidAndRevokesEveryRefreshGeneration() throws Exception {
        byte[] sid = randomSid();
        byte[] tokenHash = new byte[32];
        new SecureRandom().nextBytes(tokenHash);
        RefreshTokenRecord record = new RefreshTokenRecord();
        record.setPegawai(kasir);
        record.setSessionId(sid);
        record.setTokenHash(tokenHash);
        record.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        record.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusDays(30));
        refreshTokenRepository.saveAndFlush(record);
        String token = jwtTokenService.createAccessToken(kasir.getIdPegawai(), "kasir", sid);

        mvc.perform(post("/api/auth/logout").header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/logout").header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());
        org.junit.jupiter.api.Assertions.assertNotNull(jdbcTemplate.queryForObject(
                "SELECT revoked_at FROM refresh_token_session WHERE token_hash = ?", Object.class, tokenHash));
    }

    private void checkoutAndAssertActor(Pegawai actor, Integer spoofedId, String token) throws Exception {
        mvc.perform(post("/api/penjualan").header("Authorization", bearer(token))
                .contentType("application/json")
                .content(saleJson(spoofedId, produk.getIdProduk())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idPegawai").value(actor.getIdPegawai()));
        Integer recordedEmployee = jdbcTemplate.queryForObject(
                "SELECT id_pegawai FROM penjualan WHERE id_penjualan = "
                        + "(SELECT MAX(id_penjualan) FROM penjualan WHERE id_pegawai = ?)",
                Integer.class, actor.getIdPegawai());
        org.junit.jupiter.api.Assertions.assertEquals(actor.getIdPegawai(), recordedEmployee);
    }

    private Pegawai employee(String role) {
        Pegawai employee = new Pegawai();
        employee.setNamaPegawai("Security Test " + UUID.randomUUID());
        employee.setUsername("s-" + UUID.randomUUID().toString().substring(0, 8));
        employee.setPasswordHash("test-hash-not-used");
        employee.setPeran(role);
        employee.setAktif(true);
        return employee;
    }

    private Produk product(Kategori category, String name) {
        Produk item = new Produk();
        item.setKategori(category);
        item.setNamaProduk(name);
        item.setHarga(new BigDecimal("12000.00"));
        item.setStok(50);
        item.setAktif(true);
        return item;
    }

    private String productJson(Integer categoryId, String name, int stock) {
        return "{\"idKategori\":" + categoryId + ",\"namaProduk\":\"" + name
                + "\",\"harga\":12000.00,\"stok\":" + stock + ",\"aktif\":true}";
    }

    private String employeeJson(String name, String username, String password,
            String role, boolean active) {
        return "{\"namaPegawai\":\"" + name + "\",\"username\":\"" + username
                + "\",\"password\":\"" + password + "\",\"peran\":\"" + role
                + "\",\"aktif\":" + active + "}";
    }

    private String saleJson(Integer bodyEmployeeId, Integer productId) {
        return "{\"idPegawai\":" + bodyEmployeeId + ",\"metode\":\"Tunai\",\"detail\":[{\"idProduk\":"
                + productId + ",\"kuantitas\":1}]}";
    }

    private String bearer(String token) { return "Bearer " + token; }

    private byte[] randomSid() {
        byte[] sid = new byte[16];
        new SecureRandom().nextBytes(sid);
        return sid;
    }

    private String signedToken(Integer id, String role, byte[] sid, Instant issuedAt, byte[] secret) {
        return Jwts.builder().subject(id.toString()).claim("idPegawai", id).claim("role", role)
                .claim("sid", Base64.getUrlEncoder().withoutPadding().encodeToString(sid))
                .issuedAt(java.util.Date.from(issuedAt)).expiration(java.util.Date.from(issuedAt.plusSeconds(900)))
                .issuer(JwtTokenService.ISSUER).audience().add(JwtTokenService.AUDIENCE).and()
                .signWith(new SecretKeySpec(secret, "HmacSHA256"), Jwts.SIG.HS256).compact();
    }
}
