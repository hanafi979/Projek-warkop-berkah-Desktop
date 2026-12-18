# Walkthrough Script Draft Audit

Status: **draft untuk ditinjau; tidak dijalankan**  
Target tetap: database `sistem_informasi_warkop_walkthrough_20261213_01`, MariaDB loopback port 33119, datadir `walkthrough-test-20261213-192915\mariadb\data`, API loopback port 8080.

## File draft

- `walkthrough-test-20261213-192915\Start-WarkopWalkthrough.ps1`: guard prasyarat, verifikasi hash API/schema, start MariaDB, verifikasi identitas server, create database baru, import tujuh tabel, validasi metadata dasar, buat DB runtime user terbatas, seed Admin dengan hash API, lalu start API memakai environment proses.
- `walkthrough-test-20261213-192915\Stop-WarkopWalkthrough.ps1`: membaca state PID; memeriksa executable dan command line API/MariaDB; membuktikan port, bind, serta datadir dengan query; menghentikan API yang cocok lalu meminta graceful shutdown MariaDB. Tidak menghapus database/datadir.
- `walkthrough-test-20261213-192915\AdminHashHelper.java`: Java 21 helper interaktif, `Console.readPassword()`, PBKDF2-HMAC-SHA256 210.000 iterasi, salt 16 byte, derived key 32 byte, Base64 dan format `pbkdf2$210000$...`. Source tidak menulis password/hash ke file; output helper adalah hash saja. Helper harus dijalankan dari console interaktif, bukan pipeline/redirect.

## Urutan startup draft

1. Memeriksa file binary, datadir sudah terinisialisasi, Java 21, API JAR dan schema.
2. Membandingkan API JAR SHA-256 dengan `49866EA7FFB9AFEC894DB96F8C8D2D672EC161B780EE4929F55871A51AF5984A`; membandingkan schema dengan hash audit `01A79EC5C1C1DB4997CCC3BCB3B4F1195BB6E7561EA58AE8DB1EAFDE06230EC8`.
3. Memastikan port 3306, 33117, 33118, 33119, dan 8080 kosong. Konflik menyebabkan berhenti; tidak membunuh proses.
4. Menyalakan hanya `mariadbd.exe` dengan `--no-defaults`, datadir eksplisit, port 33119, bind 127.0.0.1.
5. Memeriksa versi, port, bind, datadir, dan database target belum ada. Jika target sudah ada, tidak mereset atau menjalankan DDL.
6. Membuat database baru, menerapkan schema walkthrough yang tidak memiliki `CREATE DATABASE`/`USE`, lalu memeriksa tujuh tabel dan jumlah kolom/FK/unique yang diharapkan.
7. Memverifikasi login administrator root lokal untuk provisioning sebelum DDL. Bila asumsi root tanpa password gagal, tampilkan pesan autentikasi yang jelas, berhenti, dan tidak mengubah password root.
8. Membuat user `warkop_walkthrough_runtime` dengan password acak dari RNG kriptografis dalam memori dan grant SELECT/INSERT/UPDATE/DELETE hanya pada database walkthrough.
9. Meminta username Admin dan hash hasil helper; menerima username hanya `^[A-Za-z0-9_.-]{3,50}$`; menolak hash selain salt Base64 22 karakter + `==` dan derived key Base64 43 karakter + `=`. Menolak username yang sudah ada; menambahkan satu akun `admin` aktif.
10. Menjalankan API JAR yang hash-nya diverifikasi dengan datasource/user walkthrough, `ddl-auto=none`, SQL init `never`, `SERVER_ADDRESS=127.0.0.1`, `SERVER_PORT=8080`, serta JWT acak 256-bit. Tidak memakai konfigurasi datasource default.
11. Health check hanya indikator awal; kesiapan DB-backed harus diperiksa melalui login dan GET terautentikasi sebelum walkthrough.

## Shutdown dan cleanup

- State file hanya memuat PID/path/port/database, bukan credential.
- MariaDB stdout/stderr diarahkan ke dua log file walkthrough, bukan pipe yang tidak dibaca; loop startup juga memeriksa process exit dan query identity.
- Stop memerlukan PID, executable path, full API JAR path dan SHA-256, command line, marker PID, serta query identitas MariaDB/datadir cocok.
- Jika CIM/command line tidak tersedia, script berhenti tanpa kill. Port saja tidak pernah menjadi dasar penghentian.
- Jika startup gagal sebelum state file dibuat, Start memakai PID handle proses yang dibuatnya ditambah CIM executable/command line dan query identitas SQL sebelum shutdown. API hanya dihentikan melalui handle yang dimulai script; jika tidak dapat diverifikasi, tidak dihentikan. Database, schema, akun yang mungkin sudah dibuat, log, dan datadir tidak dihapus. Kondisi parsial harus diaudit read-only sebelum mencoba ulang.

## Operasi yang mengubah database

Hanya setelah script disetujui dan dijalankan:

1. `CREATE DATABASE` pada instance walkthrough baru.
2. Tujuh `CREATE TABLE` dari schema yang hash-nya dikunci.
3. `CREATE USER` dan grant terbatas pada database walkthrough.
4. `INSERT` satu akun Admin pertama.

Tidak ada transaksi, detail penjualan, pembayaran, perubahan stok, atau akun Kasir otomatis. Akun Kasir dapat dibuat nanti oleh Admin melalui endpoint API, jika walkthrough menyetujui penambahan akun tersebut.

## Proteksi produksi dan kegagalan

- Nama DB target dikunci; schema disaring untuk menolak nama produksi dan `CREATE DATABASE`/`USE`.
- Tidak ada koneksi ke port 3306 atau 33118. Kedua port hanya diperiksa untuk konflik dan tidak disentuh.
- API JAR dan schema dikunci dengan SHA-256.
- Tidak ada root sebagai datasource API; root lokal hanya untuk provisioning instance uji terisolasi.
- Password DB runtime/JWT berada di memori dan environment proses anak; password Admin hanya dibaca oleh `Console.readPassword()` pada helper. Hash hanya berada di output helper dan memori saat seed, bukan file/log.
- Cleanup tidak menghapus data. Jika operasi parsial, jangan jalankan ulang sebelum status DB dibaca dan ditinjau.

## Cara menjalankan setelah persetujuan

1. Pastikan Java/Javac 21 tersedia di path yang dikunci dan terminal PowerShell interaktif.
2. Dari terminal interaktif, kompilasi helper ke folder TEMP unik, jalankan tanpa redirect agar `Console.readPassword()` tersedia, lalu hapus hanya file class yang helper hasilkan setelah proses selesai:

   ```powershell
   $helperTemp = Join-Path $env:TEMP ('WarkopAdminHash-' + [guid]::NewGuid().ToString('N'))
   New-Item -ItemType Directory -Path $helperTemp | Out-Null
   try {
       & 'C:\Program Files\Java\jdk-21.0.10\bin\javac.exe' -d $helperTemp 'D:\NetBeansProjects\SistemInformasiWarkopDesktop\walkthrough-test-20261213-192915\AdminHashHelper.java'
       if ($LASTEXITCODE -ne 0) { throw 'Kompilasi helper gagal.' }
       & 'C:\Program Files\Java\jdk-21.0.10\bin\java.exe' -cp $helperTemp AdminHashHelper
   } finally {
       Remove-Item -LiteralPath (Join-Path $helperTemp 'AdminHashHelper.class') -Force -ErrorAction SilentlyContinue
       if ((Get-ChildItem -LiteralPath $helperTemp -Force | Measure-Object).Count -eq 0) { Remove-Item -LiteralPath $helperTemp -Force }
   }
   ```

   Jangan redirect output helper ke file/log; password tidak tampil, hash saja yang dicetak untuk ditempel pada prompt Start.
3. Setelah meninjau hash dan menggunakannya pada prompt script, jalankan:

   ```powershell
   powershell.exe -NoProfile -ExecutionPolicy Bypass -File "D:\NetBeansProjects\SistemInformasiWarkopDesktop\walkthrough-test-20261213-192915\Start-WarkopWalkthrough.ps1"
   ```

4. Setelah walkthrough selesai, jalankan:

   ```powershell
   powershell.exe -NoProfile -ExecutionPolicy Bypass -File "D:\NetBeansProjects\SistemInformasiWarkopDesktop\walkthrough-test-20261213-192915\Stop-WarkopWalkthrough.ps1"
   ```

## Revisi dan pemeriksaan statis

Revisi:

- Regex hash Admin sekarang memvalidasi salt Base64 16-byte sebagai 22 karakter ditambah `==`, dan derived key Base64 32-byte sebagai 43 karakter ditambah `=`. Username diwajibkan 3–50 karakter dari allowlist `[A-Za-z0-9_.-]` sebelum digunakan pada SQL.
- MariaDB stdout/stderr diarahkan ke file log terpisah, bukan pipe yang tidak dibaca. Proses yang exit sebelum siap menyebabkan startup gagal dan log lokal ditunjuk.
- Jika startup gagal sebelum state file ada, cleanup memakai PID handle proses hasil start, mencocokkan CIM executable path/command line dan query port/bind/datadir. Jika salah satu bukti tidak tersedia, tidak ada kill/shutdown.
- API cleanup memeriksa PID, Java executable dan full path JAR pada command line sebelum menghentikan proses.
- Stop memeriksa PID, executable, full path JAR, SHA-256 JAR, command line API, executable/command line MariaDB, marker PID, port, bind, serta datadir dari SQL. Port saja tidak menjadi dasar penghentian.
- Root MariaDB hanya dipakai untuk provisioning instance terisolasi. Kegagalan autentikasi root tanpa password menghasilkan pesan berhenti sebelum DDL; password root tidak diubah.
- Instruksi helper memakai folder TEMP unik dan `finally` yang menghapus hanya `AdminHashHelper.class` hasil kompilasi; file source helper dan file lain tidak dihapus.

Pemeriksaan yang benar-benar dilakukan:

- Parser Windows PowerShell 5.1: Start dan Stop `PARSE_OK`.
- Regex dengan contoh sintetis: bentuk valid diterima; salt salah panjang, derived key salah panjang, dan karakter ilegal ditolak.
- Kompilasi `AdminHashHelper.java` dengan JDK 21: exit code 0. Helper tidak dijalankan. File `.class` hasil kompilasi sementara dibersihkan setelah pemeriksaan.
- Tidak ada SQL, MariaDB, API, Launcher, akun, password, atau hash nyata yang dibuat/dijalankan.

Keterbatasan tersisa: parser/kompilasi statis tidak membuktikan alur runtime. `Get-CimInstance` dapat dibatasi pada beberapa sesi Windows; jika demikian Stop dan cleanup fail closed dan operator perlu memeriksa proses dari sesi Windows lokal. Perlu uji prosedur stop dengan process fixture sebelum persetujuan eksekusi. Skrip mengasumsikan autentikasi root tanpa password pada datadir walkthrough; bila tidak cocok, skrip berhenti dan tidak mengubahnya.

## Audit revisi lanjutan (2026-12-13)

### Perubahan pada `Start-WarkopWalkthrough.ps1`

- `Invoke-Db` memulai pembacaan `StandardOutput` dan `StandardError` secara asynchronous (`ReadToEndAsync`) sebelum menulis stdin, menutup stdin pada `finally`, menunggu proses, mengumpulkan kedua stream, lalu memeriksa exit code. Pada kegagalan I/O ia hanya dapat menghentikan child MariaDB client yang dibuat fungsi itu; bukan server. `Process` dibuang pada semua jalur.
- `CREATE DATABASE` memakai identifier database tetap yang dibatasi skrip dan dibungkus dengan backtick MariaDB melalui konkatenasi; tidak ada input pengguna di posisi identifier.
- Runtime account, password random hex, username Admin, dan hash memiliki allowlist/format ketat sebelum dimasukkan ke SQL. Nilai string di SQL memakai single-quote; username tidak menerima apostrof, hash Base64 yang diterima tidak memuat apostrof, dan password runtime hanya hex. Database dan host akun adalah konstanta. `SHOW GRANTS` wajib menunjukkan grant terbatas pada database target dan menolak privilege luas.
- Query pemeriksaan username hanya menerima username yang lolos allowlist `[A-Za-z0-9_.-]` panjang 3–50. `INSERT` hanya menggunakan nama Admin tetap, username tervalidasi, hash berformat API, role `admin`, aktif `TRUE`, dan waktu `NOW()`.
- Hash JAR dibaca sebelum dan tepat setelah proses API dimulai. Saat startup gagal, API hanya dihentikan setelah PID, executable Java, command line `-jar "<full path>"`, waktu mulai, dan hash file saat ini yang sama dengan hash tervalidasi sebelum startup diperiksa ulang. MariaDB hanya menerima graceful shutdown setelah PID, executable, argumen port/datadir, start time serta hasil query port/bind/datadir cocok. Jika bukti hilang atau berbeda, proses dibiarkan.

### Perubahan pada `Stop-WarkopWalkthrough.ps1`

- Validasi API mencocokkan PID, executable Java, exact quoted full JAR path dalam command line, start time, serta hash file JAR terhadap hash yang dikunci dan state. Pemeriksaan identitas API dilakukan ulang tepat sebelum penghentian; `Stop-Process` memakai objek proses yang sudah diverifikasi untuk mengurangi risiko PID reuse.
- Listener hanya menjadi pemeriksaan pendamping; bukan dasar tunggal penghentian. MariaDB harus lolos pemeriksaan PID, executable, port/datadir pada command line, start time, marker PID, dan query SQL dengan tiga field yang dibandingkan masing-masing: port 33119, datadir walkthrough yang dinormalisasi, dan bind `127.0.0.1`. Identitas SQL dan proses diperiksa ulang sebelum graceful shutdown.
- Kegagalan pemeriksaan menimbulkan fail-closed tanpa menghentikan proses. Skrip tidak menghapus database, tabel, akun, marker, log, atau datadir.

### Audit konstruksi SQL statis

| Operasi | Input/quoting | Catatan MariaDB |
|---|---|---|
| `CREATE DATABASE` | Nama tetap `sistem_informasi_warkop_walkthrough_20261213_01`, dibungkus identifier quote backtick | Sintaks `CREATE DATABASE `name` CHARACTER SET ... COLLATE ...` sesuai MariaDB; tidak memakai input bebas. |
| `CREATE USER` | User tetap; host literal `127.0.0.1`; password acak hex dalam single quote | Karakter dibatasi sehingga tidak ada delimiter SQL. Akun dibuat hanya pada server lab yang sudah diidentifikasi. |
| `GRANT` | Privilege eksplisit SELECT/INSERT/UPDATE/DELETE, objek `` `db`.* `` | Tidak memakai `ALL` atau grant option. Output `SHOW GRANTS` diperiksa sebelum API dijalankan. |
| `SHOW GRANTS` | Account `'fixed_user'@'127.0.0.1'` | Account literals berasal dari konstanta tervalidasi. |
| Cek username | `SELECT COUNT(*) ... username='validated'` | Allowlist menolak quote, slash, whitespace, dan karakter SQL; tidak ada escaping manual atas input arbitrer. |
| Seed Admin | Hash dan username lolos regex, nama/role tetap literals | Format PBKDF2 API dibatasi; tidak ada password mentah pada SQL. |

Semua SQL mutatif hanya menarget instance lab port 33119 dan database tetap; tidak ada `DROP`, `TRUNCATE`, atau penghapusan. Jika provisioning terhenti setelah database/tabel/user/seed dibuat, script mempertahankan semua keadaan parsial dan tidak mencoba mengulang karena database sudah ada. Keadaan parsial perlu diperiksa manual secara read-only.

### Rancangan process-fixture (belum dijalankan)

1. Buat fixture PowerShell terisolasi di direktori TEMP unik yang hanya menjalankan proses `powershell.exe -NoProfile -Command Start-Sleep ...`; tidak menjalankan MariaDB, API, Launcher, SQL, atau membuka port.
2. Pester/unit harness mengganti fungsi pembaca CIM, pembaca process, pembaca state, pemeriksa hash, dan pemeriksa identitas SQL dengan fixture sintetis. Tidak memanggil `Stop-WarkopWalkthrough.ps1` terhadap proses sungguhan.
3. Skenario PASS sintetis: state PID + executable + quoted full JAR path + hash + start ticks sesuai; verifikator mengembalikan keputusan `eligible`. Skenario FAIL: PID berbeda/reuse, executable lain, JAR path hanya substring/tidak quoted, hash berubah, start time meleset, port/datadir/bind SQL salah, marker tidak cocok, atau CIM unavailable. Semua harus menghasilkan `fail closed` dan tidak memanggil fungsi stop/shutdown.
4. Assert secara eksplisit bahwa mock stop dan mock DB shutdown dipanggil nol kali pada seluruh skenario mismatch. Pada skenario cocok, hanya mock API stop dan mock graceful MariaDB shutdown yang tercatat; fixture process tetap berupa sleeper non-network dan tidak mengubah database.
5. Hapus hanya fixture process yang dibuat test dengan handle prosesnya setelah assert; jangan memakai pencarian/kill berdasarkan port atau nama proses global.

### Status validasi revisi ini

- Pemeriksaan revisi ini: parser Windows PowerShell 5.1.26100.10248 pada .NET Framework 4.0.30319.42000 memberi `PARSE_OK` untuk kedua skrip; empat kasus regex sintetis memberi hasil yang diharapkan (hash format valid diterima, salt pendek, key pendek, dan karakter ilegal ditolak); pencarian statis tidak menemukan `DROP DATABASE`, `DROP TABLE`, `TRUNCATE`, atau `DELETE FROM`. Tidak ada skrip Start/Stop, SQL, MariaDB, API, Launcher, database, akun, password, atau hash nyata yang dijalankan/dibuat.
- Belum dilakukan process-fixture runtime test, pengujian quoting terhadap MariaDB 11.8.10, atau walkthrough end-to-end. Karena itu draft **belum dinyatakan siap dieksekusi**.
- Perbandingan hash saat startup dan saat Stop mendeteksi JAR yang berubah dan tetap berubah. Pemeriksaan statis tidak dapat membuktikan skenario berbahaya file JAR diganti sesaat setelah startup lalu dipulihkan ke byte yang sama; jika ancaman lokal tersebut harus ditutup, perlu mekanisme tambahan untuk mempertahankan identitas/handle file selama API berjalan. Untuk kebijakan fail-closed yang menuntut bukti terhadap skenario itu, proses belum dapat dinyatakan aman hanya dari pemeriksaan hash path.
- Stop memakai ulang objek `Process` hasil pembacaan PID dan melakukan query identitas MariaDB tepat sebelum shutdown untuk memperkecil race. Ini tetap bukan pengujian terhadap race Windows nyata; fixture/runtime test masih wajib.
