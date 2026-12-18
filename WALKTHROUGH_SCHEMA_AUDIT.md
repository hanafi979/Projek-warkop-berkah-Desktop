# Walkthrough Schema Audit

Tanggal audit: 2026-12-13  
API source: `D:\NetBeansProjects\SistemInformasiWarkopAPI`  
Kandidat schema: `D:\NetBeansProjects\SistemInformasiWarkopLauncher\src\main\resources\database\schema.sql`

## Kesimpulan

API tidak memiliki migration, `schema.sql`, Flyway, atau Liquibase changelog yang dipakai saat runtime. Konfigurasi API menetapkan `spring.jpa.hibernate.ddl-auto=none`, sehingga API tidak membuat atau memvalidasi struktur tabel otomatis. File Launcher menyatakan dirinya sebagai schema awal bagi database baru dan tujuh tabelnya selaras secara nama/relasi dengan entity API, tetapi bukan artefak schema resmi yang dikonsumsi API.

Kandidat schema cocok pada nama tabel/kolom utama, tipe uang/teks/waktu, relasi, dan unique key yang tampak pada entity. Ditemukan perbedaan penting pada signedness PK/FK: entity memakai `Integer`/`Long` tanpa deklarasi unsigned untuk mayoritas ID, sementara SQL menggunakan `INT UNSIGNED`/`BIGINT UNSIGNED`. Selain itu, beberapa kolom nullable menurut default JPA tetapi `NOT NULL` pada SQL; default SQL dan CHECK/index juga tidak dideklarasikan di entity. Karena itu file ini **belum dapat dinyatakan identik sepenuhnya dengan mapping JPA**. Namun karena API memakai `ddl-auto=none`, sebagian perbedaan tersebut tidak otomatis menghalangi operasi runtime; tetap perlu validasi terhadap versi API dan uji MariaDB sebelum dipakai.

## Sumber dan batas audit

- Entity yang diperiksa: `Pegawai`, `Kategori`, `Produk`, `Penjualan`, `DetailPenjualan`, `Pembayaran`, `RefreshTokenRecord` di `src/main/java/com/warkop/api/entity/`.
- File konfigurasi API menyetel `ddl-auto=none`; tidak ditemukan schema/migration runtime pada source API.
- Kandidat SQL memuat tujuh `CREATE TABLE`, tetapi juga `CREATE DATABASE sistem_informasi_warkop` dan `USE sistem_informasi_warkop`. Dua perintah tersebut tidak boleh dijalankan apa adanya untuk walkthrough.
- Tidak ada SQL yang dijalankan dan database tidak diakses dalam audit ini.

## Struktur menurut Entity JPA

### `pegawai` — `Pegawai`

| Kolom | Mapping JPA | Nullable / default JPA |
|---|---|---|
| `id_pegawai` | `Integer`, `@Id`, `IDENTITY` | PK; tipe kolom tidak diberi `columnDefinition` |
| `nama_pegawai` | `String`, panjang 100 | NOT NULL |
| `username` | `String`, panjang 50, unique | NOT NULL, unique |
| `password_hash` | `String`, panjang 255 | NOT NULL |
| `peran` | `String`, panjang 30 | NOT NULL; inisialisasi Java `kasir` |
| `telepon` | `String`, panjang 20 | nullable |
| `aktif` | `Boolean` | NOT NULL; inisialisasi Java `true` |
| `dibuat_pada` | `LocalDateTime` | NOT NULL, tidak dapat di-update; `@PrePersist` mengisi waktu |

### `kategori` — `Kategori`

| Kolom | Mapping JPA | Nullable / default JPA |
|---|---|---|
| `id_kategori` | `Integer`, PK, `IDENTITY` | tipe kolom tidak diberi `columnDefinition` |
| `nama_kategori` | `String`, panjang 100, unique | NOT NULL, unique |
| `deskripsi` | `String`, panjang 255 | nullable |

### `produk` — `Produk`

| Kolom | Mapping JPA | Nullable / default JPA |
|---|---|---|
| `id_produk` | `Integer`, PK, `IDENTITY` | tipe kolom tidak diberi `columnDefinition` |
| `id_kategori` | relasi `ManyToOne`, FK `kategori`, wajib | NOT NULL; tipe kolom tidak dinyatakan eksplisit pada join |
| `nama_produk` | `String`, panjang 120 | NOT NULL |
| `harga` | `BigDecimal(12,2)` | NOT NULL |
| `stok` | `Integer` | NOT NULL |
| `aktif` | `Boolean` | NOT NULL |

### `penjualan` — `Penjualan`

| Kolom | Mapping JPA | Nullable / default JPA |
|---|---|---|
| `id_penjualan` | `Long`, PK, `IDENTITY` | tipe kolom tidak diberi `columnDefinition` |
| `id_pegawai` | relasi `ManyToOne`, FK `pegawai`, wajib | NOT NULL; tipe join tidak dinyatakan eksplisit |
| `tanggal_penjualan` | `LocalDateTime` | nullable menurut anotasi; `@PrePersist` mengisi jika null |
| `total` | `BigDecimal(14,2)` | nullable menurut anotasi; `@PrePersist` mengisi nol jika null |
| `status` | `String`, panjang 20 | nullable menurut anotasi; `@PrePersist` mengisi `selesai` jika null |
| `pembayaran` | relasi inverse `OneToOne` | tidak membuat kolom di tabel ini |

### `detail_penjualan` — `DetailPenjualan`

| Kolom | Mapping JPA | Nullable / default JPA |
|---|---|---|
| `id_detail` | `Long`, PK, `IDENTITY` | tipe kolom tidak diberi `columnDefinition` |
| `id_penjualan` | relasi `ManyToOne`, FK `penjualan`, wajib | NOT NULL; tipe join tidak dinyatakan eksplisit |
| `id_produk` | relasi `ManyToOne`, FK `produk`, wajib | NOT NULL; tipe join tidak dinyatakan eksplisit |
| `kuantitas` | `Integer` | NOT NULL |
| `harga_satuan` | `BigDecimal(12,2)` | nullable menurut anotasi |
| `subtotal` | `BigDecimal(14,2)` | nullable menurut anotasi |

### `pembayaran` — `Pembayaran`

| Kolom | Mapping JPA | Nullable / default JPA |
|---|---|---|
| `id_pembayaran` | `Long`, PK, `IDENTITY` | tipe kolom tidak diberi `columnDefinition` |
| `id_penjualan` | relasi `OneToOne`, FK `penjualan`, wajib | NOT NULL; keunikan berasal dari relasi one-to-one |
| `tanggal_pembayaran` | `LocalDateTime` | nullable menurut anotasi; `@PrePersist` mengisi waktu |
| `metode` | `String`, panjang 30 | NOT NULL |
| `jumlah_bayar` | `BigDecimal(14,2)` | nullable menurut anotasi |

### `refresh_token_session` — `RefreshTokenRecord`

| Kolom | Mapping JPA | Nullable / default JPA |
|---|---|---|
| `id_token` | `Long`, PK, `IDENTITY` | NOT NULL; tipe ID tidak dinyatakan unsigned |
| `session_id` | `byte[]`, `BINARY(16)` | NOT NULL |
| `id_pegawai` | relasi `ManyToOne`, `INT UNSIGNED`, FK `pegawai` | NOT NULL |
| `token_hash` | `byte[]`, `BINARY(32)`, unique | NOT NULL, unique |
| `created_at` | `LocalDateTime`, `DATETIME(6)` | NOT NULL |
| `expires_at` | `LocalDateTime`, `DATETIME(6)` | NOT NULL |
| `used_at` | `LocalDateTime`, `DATETIME(6)` | nullable |
| `revoked_at` | `LocalDateTime`, `DATETIME(6)` | nullable |
| `replaced_by_id` | self-reference `ManyToOne` ke `id_token` | nullable; tipe join tidak dinyatakan unsigned |
| `revoke_reason` | `String`, panjang 32 | nullable |

## Struktur menurut `schema.sql`

Urutan tabel dan ketergantungan: `pegawai`, `kategori`, `produk`, `penjualan`, `detail_penjualan`, `pembayaran`, `refresh_token_session`. Semua tabel memakai InnoDB, `utf8mb4`, dan `utf8mb4_unicode_ci`.

| Tabel | Kolom dan tipe SQL | PK / unique / index | Foreign key dan CHECK |
|---|---|---|---|
| `pegawai` | `id_pegawai INT UNSIGNED AI NOT NULL`; `nama_pegawai VARCHAR(100) NOT NULL`; `username VARCHAR(50) NOT NULL`; `password_hash VARCHAR(255) NOT NULL`; `peran VARCHAR(30) NOT NULL DEFAULT 'kasir'`; `telepon VARCHAR(20) NULL`; `aktif BOOLEAN NOT NULL DEFAULT TRUE`; `dibuat_pada DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP` | PK `id_pegawai`; unique `uq_pegawai_username(username)` | — |
| `kategori` | `id_kategori INT UNSIGNED AI NOT NULL`; `nama_kategori VARCHAR(100) NOT NULL`; `deskripsi VARCHAR(255) NULL` | PK `id_kategori`; unique `uq_kategori_nama(nama_kategori)` | — |
| `produk` | `id_produk INT UNSIGNED AI NOT NULL`; `id_kategori INT UNSIGNED NOT NULL`; `nama_produk VARCHAR(120) NOT NULL`; `harga DECIMAL(12,2) NOT NULL`; `stok INT UNSIGNED NOT NULL DEFAULT 0`; `aktif BOOLEAN NOT NULL DEFAULT TRUE` | PK `id_produk`; index `idx_produk_kategori(id_kategori)` | FK `fk_produk_kategori` → `kategori(id_kategori)`, update CASCADE/delete RESTRICT; CHECK `harga >= 0` |
| `penjualan` | `id_penjualan BIGINT UNSIGNED AI NOT NULL`; `id_pegawai INT UNSIGNED NOT NULL`; `tanggal_penjualan DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP`; `total DECIMAL(14,2) NOT NULL DEFAULT 0.00`; `status VARCHAR(20) NOT NULL DEFAULT 'selesai'` | PK `id_penjualan`; index `idx_penjualan_pegawai(id_pegawai)`; index `idx_penjualan_tanggal(tanggal_penjualan)` | FK `fk_penjualan_pegawai` → `pegawai`, update CASCADE/delete RESTRICT; CHECK `total >= 0` |
| `detail_penjualan` | `id_detail BIGINT UNSIGNED AI NOT NULL`; `id_penjualan BIGINT UNSIGNED NOT NULL`; `id_produk INT UNSIGNED NOT NULL`; `kuantitas INT UNSIGNED NOT NULL`; `harga_satuan DECIMAL(12,2) NOT NULL`; `subtotal DECIMAL(14,2) NOT NULL` | PK `id_detail`; indexes `idx_detail_penjualan(id_penjualan)`, `idx_detail_produk(id_produk)` | FK ke `penjualan` dan `produk`, update CASCADE/delete RESTRICT; CHECK `kuantitas > 0`, `harga_satuan >= 0`, `subtotal >= 0` |
| `pembayaran` | `id_pembayaran BIGINT UNSIGNED AI NOT NULL`; `id_penjualan BIGINT UNSIGNED NOT NULL`; `tanggal_pembayaran DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP`; `metode VARCHAR(30) NOT NULL`; `jumlah_bayar DECIMAL(14,2) NOT NULL` | PK `id_pembayaran`; unique `uq_pembayaran_penjualan(id_penjualan)` | FK `fk_pembayaran_penjualan` → `penjualan`, update CASCADE/delete RESTRICT; CHECK `jumlah_bayar > 0` |
| `refresh_token_session` | `id_token BIGINT UNSIGNED AI NOT NULL`; `session_id BINARY(16) NOT NULL`; `id_pegawai INT UNSIGNED NOT NULL`; `token_hash BINARY(32) NOT NULL`; `created_at DATETIME(6) NOT NULL`; `expires_at DATETIME(6) NOT NULL`; `used_at DATETIME(6) NULL`; `revoked_at DATETIME(6) NULL`; `replaced_by_id BIGINT UNSIGNED NULL`; `revoke_reason VARCHAR(32) NULL` | PK `id_token`; unique `uq_refresh_token_hash(token_hash)`; indexes `idx_refresh_session_created(session_id,created_at)`, `idx_refresh_session_revoked(session_id,revoked_at)`, `idx_refresh_pegawai_revoked(id_pegawai,revoked_at)`, `idx_refresh_replaced_by(replaced_by_id)` | FK ke `pegawai` dan self-FK ke `refresh_token_session(id_token)`, update CASCADE/delete RESTRICT |

Semua ID SQL menggunakan `AUTO_INCREMENT`; tidak ada composite primary key. CHECK tidak tercermin sebagai anotasi entity. Tidak ada index eksplisit di entity selain unique yang dipetakan lewat `unique=true`.

## Perbandingan dan perbedaan

| Area | Hasil | Detail |
|---|---|---|
| Nama tujuh tabel | Cocok | Setiap `@Table(name=...)` entity mempunyai tabel dengan nama sama. |
| Nama kolom | Cocok | Nama kolom eksplisit sama; kolom relasi memakai nama `@JoinColumn` yang cocok. |
| Integer/Bigint signedness | **Berbeda / risiko utama** | SQL menggunakan unsigned untuk PK/FK numerik serta `produk.stok` dan `detail_penjualan.kuantitas`. Entity Java memakai `Integer`/`Long`; mayoritas `@Column`/`@JoinColumn` tidak menetapkan `UNSIGNED`. Pengecualian eksplisit ialah `RefreshTokenRecord.id_pegawai INT UNSIGNED`. Jika Hibernate membentuk atau memvalidasi DDL, signedness dapat berbeda. Dengan `ddl-auto=none`, Hibernate tidak melakukan validasi schema otomatis; nilai normal nonnegatif tetap dapat dipakai tetapi rentang representasi Java tetap signed. |
| `harga_satuan`, `subtotal` | Nullable berbeda | JPA tidak menetapkan `nullable=false` sehingga default anotasi adalah nullable; SQL `NOT NULL`. API checkout mengisi nilai ini, tetapi ketidakcocokan mapping tetap ada. |
| `tanggal_penjualan`, `total`, `status` | Nullable berbeda | JPA tidak menyatakan `nullable=false`; SQL menyatakan NOT NULL. `@PrePersist` mengisi nilai saat objek baru disimpan, tetapi itu bukan deklarasi nullable pada metadata. |
| `tanggal_pembayaran`, `jumlah_bayar` | Nullable berbeda | JPA tidak menyatakan NOT NULL; SQL menetapkan NOT NULL. `tanggal_pembayaran` mendapat nilai `@PrePersist`; `jumlah_bayar` harus diisi oleh alur pembayaran. |
| `tanggal_penjualan` / `tanggal_pembayaran` | Tipe kompatibel | Entity `LocalDateTime`; SQL `DATETIME`. Tidak ada zona waktu tersimpan pada tipe tersebut. |
| `dibuat_pada` | Tipe kompatibel | Entity `LocalDateTime`; SQL `DATETIME`. `@PrePersist` menetapkan waktu, SQL juga menyediakan default. |
| Refresh-token timestamp | Cocok | Entity eksplisit `DATETIME(6)` untuk empat field waktu; SQL memakai `DATETIME(6)`. Nullable untuk `used_at`/`revoked_at` cocok. |
| Panjang String | Cocok | Panjang setiap kolom String pada SQL sama dengan `length` entity; `revoke_reason` 32 juga cocok. |
| DECIMAL | Cocok | Presisi/skala harga dan nilai uang sama dengan `BigDecimal` entity. |
| BINARY | Cocok | `session_id BINARY(16)` dan `token_hash BINARY(32)` ditentukan eksplisit pada entity dan SQL. |
| Primary key dan identity | Cocok secara fungsi, signedness berbeda | Semua entity memakai `IDENTITY`; seluruh PK SQL `AUTO_INCREMENT`. Perbedaan unsigned dijelaskan di atas. |
| FK dan relasi | Relasi cocok | FK SQL sesuai relasi `ManyToOne`, `OneToOne`, dan self-reference. Entity tidak menentukan aksi ON UPDATE/DELETE; SQL memakai CASCADE saat update dan RESTRICT saat delete. |
| Unique | Cocok | Username, nama kategori, `pembayaran.id_penjualan` (one-to-one), dan hash token unik pada kedua sisi. |
| Index non-unique | SQL lebih lengkap | Indeks FK/tanggal/session didefinisikan di SQL, tidak dinyatakan eksplisit dalam entity. Hibernate DDL akan dapat membuat indeks berbeda; dengan `ddl-auto=none` indeks SQL tetap dipakai DB. |
| Defaults | SQL lebih ketat/lebih kaya | SQL punya default `peran`, boolean, stok, waktu, total, dan status. Entity tidak menyatakan sebagian default DB; beberapa nilai diisi Java lewat initializer/`@PrePersist`. Perilaku insert API perlu dipastikan mengirim nilai yang diperlukan. |
| CHECK | SQL memiliki constraint tambahan | CHECK harga, total, kuantitas, subtotal, jumlah bayar tidak dideklarasikan entity. Nilainya konsisten dengan validasi bisnis normal, tetapi request yang tidak sah akan ditolak DB. |
| Engine/charset/collation | SQL menetapkan; entity tidak | Seluruh tabel InnoDB/utf8mb4. Ini bukan konflik JPA, tetapi bukan metadata yang berasal dari entity. |
| Nullable pada pegawai/kategori/produk/token | Umumnya cocok | Kolom wajib dan nullable selaras, kecuali detail yang dicatat terpisah seperti signedness/default. |

## Keputusan schema yang direkomendasikan

1. Jangan mengubah file asli `schema.sql`.
2. Untuk walkthrough, gunakan database baru dengan nama walkthrough khusus dan pastikan skrip menghapus hanya baris `CREATE DATABASE sistem_informasi_warkop` serta `USE sistem_informasi_warkop`, kemudian memilih database walkthrough secara eksplisit. Jangan pernah mengirim dua perintah asli tersebut ke client SQL.
3. Sebelum eksekusi, simpan salinan DDL khusus walkthrough dalam folder eksperimen dan cocokkan/hash terhadap tujuh definisi tabel kandidat yang telah ditinjau. Hentikan jika jumlah/nama tabel tidak tepat atau nama database produksi masih muncul pada perintah database.
4. Perlakukan signedness dan nullable sebagai perbedaan mapping yang perlu dicatat. Jangan melakukan ALTER atau mengubah schema API secara ad hoc. Karena source API memakai `ddl-auto=none`, gunakan skema kandidat yang sudah divalidasi sebelumnya terhadap MariaDB dan jalankan smoke test API sebelum login Desktop.
5. Sebelum menganggap schema siap, uji login, pembacaan produk/kategori/dashboard/riwayat pada database walkthrough. Tidak ada transaksi yang diperlukan untuk menyiapkan halaman baca.
6. Untuk operasi runtime API, gunakan user DB khusus walkthrough dengan grant hanya pada database walkthrough; jangan gunakan `root` sebagai datasource API. Hak `CREATE` sementara hanya diperlukan untuk tahap setup tabel oleh administrator lokal, bukan untuk API runtime.

## Risiko kompatibilitas API

- Karena `ddl-auto=none`, API dapat mulai meskipun beberapa tabel/kolom tidak ada; `/api/health` saja tidak membuktikan akses DB maupun kesiapan aplikasi.
- Signedness unsigned SQL versus tipe Java signed tidak sepadan sepenuhnya. Selain ID dan FK numerik, `produk.stok INT UNSIGNED` dipetakan ke `Integer` dan `detail_penjualan.kuantitas INT UNSIGNED` dipetakan ke `Integer`. Nilai nonnegatif dalam rentang Java normal umumnya dapat dipetakan, tetapi schema validation dan nilai di atas batas signed Java berisiko gagal.
- Kolom SQL `NOT NULL` sementara anotasi JPA nullable dapat menyebabkan kegagalan persistensi hanya pada jalur yang mengirim null.
- CHECK dapat menolak nilai negatif/nol yang lolos dari jalur tertentu; seharusnya input itu tidak sah, tetapi tetap perlu uji jalur API.
- Default SQL dan initializer Java bisa menghasilkan perilaku berbeda untuk insert SQL langsung. Seeder harus memasukkan nilai wajib eksplisit.
- File SQL kandidat menyebut database produksi secara eksplisit pada `CREATE DATABASE` dan `USE`; pemakaian tanpa transformasi serta pemeriksaan target berisiko menyasar database yang salah.

## Status

Audit statis selesai. Tidak ada SQL, koneksi database, atau server yang dijalankan. Rekomendasi: kandidat dapat menjadi dasar schema walkthrough **hanya setelah** DDL dipisahkan dari nama DB produksi, tujuh tabel diverifikasi terhadap entity API, dan perbedaan signedness/nullability di atas diterima secara eksplisit untuk pengujian `ddl-auto=none`.
