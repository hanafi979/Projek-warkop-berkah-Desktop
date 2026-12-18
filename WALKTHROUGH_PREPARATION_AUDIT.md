# Walkthrough Preparation Audit

Tanggal: 2026-12-13

## 1. Schema walkthrough

Schema sumber: `D:\NetBeansProjects\SistemInformasiWarkopLauncher\src\main\resources\database\schema.sql`  
SHA-256 sumber: `252FEF9FEE34AA5BB641DD85352FECBFA2DF349AA4C4D0154B52DA8C5C46F328`

Salinan walkthrough: `D:\NetBeansProjects\SistemInformasiWarkopDesktop\walkthrough-test-20261213-192915\schema-walkthrough.sql`  
SHA-256 salinan: `01A79EC5C1C1DB4997CCC3BCB3B4F1195BB6E7561EA58AE8DB1EAFDE06230EC8`

Salinan menghapus perintah pembuatan dan pemilihan database sumber. Perbandingan statis menunjukkan tujuh pernyataan `CREATE TABLE` tetap ada dan setiap definisi tabel sama dengan sumber setelah normalisasi whitespace. Pemeriksaan salinan tidak menemukan nama database produksi ataupun perintah `CREATE DATABASE`/`USE`. File asli tidak diubah.

Tabel: `pegawai`, `kategori`, `produk`, `penjualan`, `detail_penjualan`, `pembayaran`, `refresh_token_session`.

Salinan ini hanya DDL awal untuk database kosong. Ia bukan migration dan tidak boleh diterapkan pada database yang sudah memiliki tabel/data.

## 2. Akun awal dan autentikasi

- API tidak memiliki seeder atau initializer akun pertama. Login mencari pegawai yang sudah ada; akun harus aktif dan ada di `pegawai`.
- Endpoint login adalah `POST /api/auth/login`.
- API menyediakan `POST /api/pegawai` untuk membuat pegawai, tetapi aturan SecurityConfig membatasi route pegawai kepada ADMIN. Jadi endpoint ini tidak dapat membuat Admin pertama pada database kosong.
- Cara menyiapkan Admin pertama adalah seeding terkontrol pada database walkthrough saja, menggunakan hash yang sesuai API. Setelah Admin dapat login, akun Kasir dapat dibuat melalui endpoint pegawai yang dilindungi ADMIN.
- Algoritma password: PBKDF2-HMAC-SHA256, 210.000 iterasi, salt acak 16 byte, derived key 32 byte. Format penyimpanan diverifikasi pada source verifier: `pbkdf2$210000$<Base64 salt>$<Base64 hash>`.
- Nilai peran dinormalisasi menjadi huruf kecil pada service (`admin`, `kasir`); otorisasi Spring menggunakan role `ADMIN`/`KASIR` melalui konversi role aplikasi.
- Tidak ditemukan endpoint registrasi publik atau cara aman membuat Admin pertama tanpa akses database langsung.

## 3. Kebutuhan data awal per halaman

| Halaman | Data minimum untuk walkthrough baca |
|---|---|
| Login | Satu akun Admin dan satu akun Kasir aktif dengan hash yang kompatibel. |
| Dashboard | Endpoint summary dapat mengembalikan nilai nol; satu atau beberapa transaksi diperlukan hanya untuk melihat baris transaksi terbaru yang terisi. |
| Kasir | Kategori aktif dan produk aktif; produk sebaiknya memiliki stok positif agar alur keranjang dapat diperiksa tanpa perlu checkout. |
| Kategori | Tidak wajib untuk menampilkan halaman; satu-dua kategori membuat tabel tidak kosong. |
| Produk/Kelola Menu | Kategori dan produk aktif/nonaktif untuk memeriksa daftar dan filter. |
| Riwayat | Tidak wajib; tanpa penjualan akan tampil kosong. Untuk uji tampilan data perlu transaksi, tetapi transaksi tidak diperlukan untuk walkthrough baca dasar. |
| Laporan | Tidak wajib; periode kosong harus tampil dengan angka nol/rekap tanggal. Data pendapatan memerlukan transaksi selesai beserta pembayaran. |

Untuk menghindari perubahan data transaksi, walkthrough pertama sebaiknya memakai akun, kategori, dan produk uji saja. Dashboard, Riwayat, dan Laporan dapat diverifikasi melalui empty state. Jangan membuat penjualan hanya demi mengisi tabel tanpa persetujuan terpisah.

## 4. Risiko dan rekomendasi

1. API source default menunjuk ke `localhost:3306/sistem_informasi_warkop`; jangan menjalankannya memakai default. Proses API walkthrough harus menerima URL database walkthrough melalui environment proses, `ddl-auto=none`, SQL init `never`, dan bind `127.0.0.1:8080`.
2. Tabel akun pertama memerlukan akses seed karena endpoint pembuatan pegawai ADMIN-protected. Seeder harus terbatas pada database walkthrough yang diverifikasi, tanpa menyalin akun/credential produksi.
3. User DB runtime API harus dibuat khusus walkthrough dengan grant minimum pada database walkthrough; `root` tidak boleh menjadi user datasource API.
4. Jangan menjalankan API sebelum schema tujuh tabel tersedia. `/api/health` bukan bukti schema/database siap.
5. Perbedaan signedness ID dan nullable JPA/SQL tercatat di `WALKTHROUGH_SCHEMA_AUDIT.md`; schema sudah pernah divalidasi sebagai kandidat, tetapi walkthrough tetap perlu memeriksa tujuh tabel setelah import sebelum API hidup.
6. Auto-refresh Desktop memanggil endpoint baca. Jangan membuka transaksi/checkout saat ini; login/refresh dapat menambahkan baris sesi pada tabel test, yang memang bagian dari autentikasi walkthrough.
7. Endpoint yang menambah pegawai/produk/kategori akan menulis data walkthrough. Gunakan hanya setelah database target dan user test terverifikasi.

## Status audit

Schema salinan dibuat dan dicocokkan secara statis. Mekanisme akun dan kebutuhan halaman diperiksa dari source API/Desktop. Tidak ada SQL yang dijalankan, tidak ada MariaDB/API/Launcher yang dinyalakan, dan tidak ada database yang dibuat atau diubah dalam tahap ini.
