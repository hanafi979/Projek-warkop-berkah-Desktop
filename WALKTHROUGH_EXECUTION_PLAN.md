# Walkthrough Execution Plan

Tanggal rencana: 2026-12-13  
Status: **rencana saja — belum ada SQL, server, API, atau helper dijalankan**

## Artefak dan target yang dikunci

- MariaDB binary: `D:\NetBeansProjects\SistemInformasiWarkopLauncher\dist-portable-responsive-20261212-114316-ed3ea374\WarkopLauncher\app\mariadb-11.8.10-winx64\bin`
- Datadir walkthrough: `D:\NetBeansProjects\SistemInformasiWarkopDesktop\walkthrough-test-20261213-192915\mariadb\data`
- Port MariaDB: `33119`, bind `127.0.0.1`
- Database: `sistem_informasi_warkop_walkthrough_20261213_01`
- Schema yang ditinjau: `walkthrough-test-20261213-192915\schema-walkthrough.sql`
- API JAR staging yang ditemukan: `D:\NetBeansProjects\SistemInformasiWarkopLauncher\staging\api\target\SistemInformasiWarkopAPI-0.0.1-SNAPSHOT.jar`
- SHA-256 JAR yang ditemukan: `7693C0CAA1F32531DE4ABD32A662EFCB8A03E653739C7506DBB27F98E3C52733`
- Waktu modifikasi JAR saat audit: 2026-12-10 20:01:27. JAR berada di staging Launcher; source API saat ini memiliki timestamp perubahan lebih baru, sehingga sebelum eksekusi harus membandingkan source dan isi JAR/build identity. Jangan menyebutnya cocok dengan source terkini hanya dari nama file atau hash.
- API hanya boleh bind `127.0.0.1:8080`; datasource wajib URL eksplisit ke port 33119 dan database walkthrough. Jangan memakai default source `localhost:3306/sistem_informasi_warkop` atau Launcher production `127.0.0.1:33118`.

## Urutan eksekusi yang direncanakan

### 1. Pemeriksaan pra-start

1. Verifikasi keberadaan `mariadbd.exe`, `mariadb.exe`, `mariadb-admin.exe`, Java 21, API JAR, schema walkthrough, dan datadir yang tepat.
2. Hitung SHA-256 API JAR lagi dan pastikan build/source identity. Karena JAR staging yang ditemukan lebih lama daripada sebagian source API, hentikan jika belum dibangun dari source yang hendak diuji. Build hanya ke output staging terpisah setelah persetujuan.
3. Periksa listener dan proses untuk port 3306, 33117, 33118, 33119, 8080. Jika salah satu port konflik, tidak menghentikan proses; hentikan setup dan laporkan.
4. Verifikasi datadir walkthrough melalui file path yang disiapkan dan, setelah MariaDB hidup, cocokkan `VERSION()`, `@@port`, `@@datadir`, serta `@@bind_address`. Jangan membaca atau menghubungi instance pada port produksi.
5. Pastikan database walkthrough belum ada sebelum membuatnya. Jika sudah ada, tidak drop, truncate, reset, atau menginisialisasi ulang; beralih hanya ke audit read-only atau berhenti.

### 2. MariaDB dan schema

1. Jalankan binary lab dengan `--no-defaults` sebagai argumen pertama, `--basedir` dan `--datadir` eksplisit, port 33119 dan bind 127.0.0.1. Jangan memuat konfigurasi XAMPP atau datadir portable produksi.
2. Setelah identitas server diverifikasi, buat database walkthrough dengan charset/collation yang dinyatakan pada DDL.
3. Eksekusi hanya `schema-walkthrough.sql` pada database yang dipilih eksplisit. File tersebut berisi tujuh tabel dan tidak mengandung `CREATE DATABASE`, `USE`, atau nama database produksi. Jangan gunakan `schema.sql` asli langsung.
4. Baca metadata `information_schema` setelah DDL dan wajib cocokkan tujuh tabel, kolom, tipe, presisi datetime, nullable, PK, unique, index, FK, serta CHECK. Jika ada mismatch, hentikan dan jangan hidupkan API.

### 3. User database runtime

- Kredensial administrator MariaDB hanya digunakan untuk provisioning instance baru dan hanya dalam memori/interaksi lokal. Jangan simpan kredensial root.
- Buat username runtime khusus walkthrough dan password acak dengan `RNGCryptoServiceProvider` (`GetBytes`) agar kompatibel dengan Windows PowerShell 5.1/.NET Framework.
- Password database hanya berada di memori proses; kirim statement user/grant lewat stdin pipe ke client MariaDB, bukan command line, file SQL, atau log. Escape literal SQL dengan benar dan bersihkan byte/char array setelah dipakai.
- Grant runtime dibatasi ke database walkthrough saja: `SELECT`, `INSERT`, `UPDATE`, `DELETE`. Tidak ada grant global, `CREATE`, `ALTER`, `DROP`, atau `GRANT OPTION`.
- Uji login runtime DB dan `SHOW GRANTS`, tanpa mencetak password.

### 4. Admin pertama

API tidak memiliki migration/seeder akun pertama. `POST /api/pegawai` memerlukan ADMIN, sehingga tidak dapat membuat Admin pertama. Source encoder API di `PegawaiService.hashPassword` menggunakan `PBKDF2WithHmacSHA256`, 210.000 iterasi, salt acak 16 byte, derived key 32 byte, Base64 standar, dan format `pbkdf2$210000$<salt>$<hash>`; verifier membandingkan dengan `MessageDigest.isEqual`.

Rencana bootstrap yang tidak mengubah API:

1. Pakai helper Java satu-kali di folder TEMP walkthrough, dikompilasi dengan JDK 21. Helper memanggil `Console.readPassword()` agar password tidak tampil, membuat salt via `SecureRandom`, memakai `PBEKeySpec` + `SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")`, lalu mencetak hanya hash ke stdout (tanpa password). Hapus helper/byte array setelah pemakaian; jangan simpan password/hash di source proyek atau log. Hash hanya ditampung in-memory dan diteruskan ke koneksi DB.
2. Sebelum INSERT, query username yang dipilih di DB walkthrough. Jika sudah ada, berhenti—jangan overwrite.
3. Seed satu baris `pegawai` dengan `nama_pegawai`, username walkthrough unik, hash hasil helper, `peran='admin'`, `aktif=TRUE`, waktu pembuatan eksplisit, dan telepon opsional. Jangan memakai username/password/hash produksi.
4. Verifikasi login Admin ke API walkthrough. Setelah itu akun Kasir sebaiknya dibuat melalui endpoint `POST /api/pegawai` yang terlindungi Admin agar API sendiri meng-hash password. Isi role `kasir` dan `aktif=true`; pastikan proses request tidak merekam password atau body autentikasi.
5. Jangan membuat penjualan/pembayaran dalam walkthrough baca saja.

### 5. API walkthrough

Sebelum API dinyalakan, wajib ada schema lengkap dan login runtime DB sukses. Jalankan JAR yang sudah dibuktikan berasal dari source API yang dipilih. Semua konfigurasi diberikan ke proses anak melalui environment, bukan `application.properties`:

- `SPRING_DATASOURCE_URL=jdbc:mariadb://127.0.0.1:33119/sistem_informasi_warkop_walkthrough_20261213_01?sslMode=disable`
- `SPRING_DATASOURCE_USERNAME=<user runtime walkthrough>`
- `SPRING_DATASOURCE_PASSWORD=<password runtime dalam memori>`
- `SPRING_JPA_HIBERNATE_DDL_AUTO=none`
- `SPRING_SQL_INIT_MODE=never`
- `SERVER_ADDRESS=127.0.0.1`
- `SERVER_PORT=8080`
- `JWT_SECRET_BASE64=<random 256-bit secret dalam memori>`

JWT dibuat dengan `RNGCryptoServiceProvider` dan Base64, sehingga dapat berjalan di Windows PowerShell 5.1/.NET Framework. Set nilai hanya pada `ProcessStartInfo.EnvironmentVariables` milik proses API; jangan mengubah environment pengguna. Hilangkan variabel dari objek konfigurasi sesegera mungkin setelah `Process.Start`. Redirect log API ke folder walkthrough dan redaksi nilai sensitif sebelum ditulis.

Verifikasi API berlapis: health `/api/health`, operasi read-only terautentikasi yang benar-benar query DB, login Admin, login Kasir, lalu GET kategori/produk/dashboard/riwayat. Health UP sendiri tidak membuktikan DB siap. Operasi login menulis refresh-session pada DB walkthrough; ini perubahan yang diharapkan hanya di DB test.

## File yang diperlukan dan fungsi

Belum ada script dibuat pada tahap ini. Rancangan file untuk tahap setelah persetujuan:

| File draft | Fungsi |
|---|---|
| `Start-WarkopWalkthrough.ps1` | Guard path/port/target, start MariaDB, verifikasi server, buat DB baru, terapkan schema, validasi metadata, buat runtime DB user minimal, seed Admin dari helper interaktif, start API dengan env proses, verifikasi API, cleanup jika langkah gagal. Tidak membuat Kasir otomatis sebelum login Admin berhasil. |
| `Stop-WarkopWalkthrough.ps1` | Verifikasi identitas API/MariaDB sebelum stop. API diverifikasi dengan PID tercatat, executable Java, command line JAR tepat. MariaDB diverifikasi PID tercatat, executable `mariadbd.exe`, command line memuat port/datadir yang tepat, lalu verifikasi SQL `@@port`/`@@datadir`; shutdown graceful melalui koneksi loopback. Tidak pernah menghentikan hanya berdasarkan port. |
| `AdminHashHelper.java` (temporary, bukan source API) | Membaca password tersembunyi melalui `Console.readPassword`, menghasilkan format hash API; tidak ditaruh di repo/source aplikasi. Dihapus setelah proses selesai. |
| `schema-walkthrough.sql` | Sudah tersedia sebagai DDL yang disanitasi; dipakai hanya untuk database baru yang telah diverifikasi. |

Script hanya draft sampai ditinjau dan disetujui. Tidak ada script yang dijalankan otomatis.

## Cleanup dan stop aman

- Jika startup gagal setelah MariaDB hidup, stop hanya API yang PID + executable + command line-nya cocok dengan JAR walkthrough, kemudian verifikasi identitas instance dan minta `mariadb-admin shutdown` ke 127.0.0.1:33119. Jangan hapus datadir atau database.
- Stop script menolak berjalan bila pidfile hilang/kedaluwarsa, process image tidak cocok, command line tidak memuat argumen datadir/port yang benar, atau query server menunjukkan identitas berbeda.
- Jika pemeriksaan command line Windows/CIM tidak tersedia, fail closed dan tidak menghentikan proses; operator dapat menghentikan lewat terminal server yang memang diluncurkan oleh walkthrough. Tidak ada fallback `Stop-Process` berdasarkan port saja.
- Startup cleanup tidak menghapus akun, schema, database, log, atau datadir yang telah dibuat. Kegagalan parsial dicatat dan setup selanjutnya mulai dengan pemeriksaan read-only.

## Risiko, rollback, dan batas walkthrough

- API source menggunakan `ddl-auto=none`; ia bisa terlihat sehat meski DB/schema salah atau kurang. Wajib metadata validation dan DB-backed GET.
- Kandidat schema memiliki mismatch signedness dan nullable JPA/SQL yang didokumentasikan di `WALKTHROUGH_SCHEMA_AUDIT.md`. Jangan mengubah DDL saat eksekusi tanpa audit/approval baru.
- JAR staging ditemukan bertanggal 2026-12-10 sedangkan source API menunjukkan perubahan lebih baru. Hash JAR tercatat di atas; build identity belum dibuktikan. Ini blocker sebelum start API.
- Database kosong cukup untuk empty-state Dashboard/Riwayat/Laporan. Kategori dan produk uji diperlukan agar katalog Kasir dan kelola menu berisi. Tidak ada penjualan untuk walkthrough baca.
- Login/refresh membuat row token session dan Desktop dapat menyimpan sesi lokal untuk akun test. Logout setelah pemeriksaan; jangan melakukan checkout, pembayaran, pembatalan, atau perubahan stok tanpa persetujuan.
- Rollback berarti menghentikan proses walkthrough dengan identitas terverifikasi. Jangan menghapus DB/datadir; penghapusan memerlukan persetujuan terpisah.

## Tindakan manual pengguna

1. Meninjau dan menyetujui script draft sebelum dijalankan.
2. Menentukan username Admin walkthrough dan memasukkan password uji melalui prompt tersembunyi saat helper meminta; password tidak dikirim ke chat.
3. Menyetujui apakah kategori/produk contoh walkthrough boleh dibuat. Tidak diperlukan untuk menampilkan halaman kosong, tetapi diperlukan untuk walkthrough katalog Kasir.
4. Melakukan walkthrough tanpa transaksi, lalu menjalankan stop script dan logout dari Desktop.

## Status

Dokumen rencana dibuat dari audit statis dan artefak walkthrough yang telah tersedia. Tidak ada SQL, database, server, API, Launcher, akun, hash nyata, atau credential yang dibuat/diubah dalam tahap ini.
