# Walkthrough Admin Seed Audit

Tanggal audit: 2026-12-13  
Target: database walkthrough baru saja; tidak ada database yang diakses.

## Encoder dan verifier

- Encoder: `SistemInformasiWarkopAPI/src/main/java/com/warkop/api/service/PegawaiService.java`, method privat `hashPassword`.
- Verifier: `SistemInformasiWarkopAPI/src/main/java/com/warkop/api/service/Pbkdf2PasswordVerifier.java`, method `verify` dan `parse`.
- API tidak mengekspos endpoint publik untuk menghasilkan hash dan encoder bersifat privat pada service. Verifier hanya memvalidasi hash tersimpan; ia bukan generator hash.

### Format dan parameter

Source encoder/verifier menetapkan:

- Algoritma: `PBKDF2WithHmacSHA256`.
- Iterasi: `210000`.
- Salt: 16 byte acak melalui `SecureRandom`.
- Derived key: 256 bit / 32 byte.
- Encoding: Base64 standar Java untuk salt dan derived key.
- Format: `pbkdf2$210000$<Base64(salt)>$<Base64(derivedKey)>`.
- Password diproses melalui `PBEKeySpec`; buffer password pada spec dibersihkan di `finally`.
- Verifikasi mendekode salt/hash, menghitung ulang derived key dengan parameter yang sama, lalu membandingkan byte menggunakan `MessageDigest.isEqual`.

Contoh format sintetis (placeholder, bukan hash/credential nyata):

```text
pbkdf2$210000$<BASE64_SALT_16_BYTE_SYNTHETIC>$<BASE64_DERIVED_KEY_32_BYTE_SYNTHETIC>
```

Jangan gunakan placeholder tersebut sebagai nilai akun. Base64 tidak mengenkripsi hash; hash tetap merupakan data autentikasi sensitif.

## Kolom wajib akun Admin pertama

Berdasarkan `Pegawai`, `PegawaiRequest`, dan validasi `PegawaiService`, akun awal memerlukan:

| Kolom | Syarat |
|---|---|
| `nama_pegawai` | Wajib, tidak kosong, maksimum 100 karakter |
| `username` | Wajib, tidak kosong, maksimum 50 karakter, unik |
| `password_hash` | Wajib, hash format API; password mentah tidak boleh disimpan |
| `peran` | Wajib dan harus `admin` (service menyimpan lowercase) |
| `aktif` | Wajib dan harus `TRUE` agar dapat login |
| `telepon` | Opsional, maksimum 20 karakter bila diisi |
| `id_pegawai` | Dibuat oleh AUTO_INCREMENT |
| `dibuat_pada` | Diisi oleh `@PrePersist` pada insert JPA atau default SQL saat direct seed |

Untuk direct seed, sebaiknya isi `dibuat_pada` eksplisit dengan waktu lokal database yang sesuai dan kolom wajib lain secara eksplisit. Jangan menyalin username, password, atau hash dari database lain.

## Mekanisme akun pertama

- Login memakai `POST /api/auth/login` dan membutuhkan baris `pegawai` yang sudah ada serta aktif.
- Tidak ditemukan seeder atau initializer akun pertama.
- `POST /api/pegawai` dapat membuat pegawai dan memanggil encoder API, tetapi route tersebut dilindungi role ADMIN. Dengan demikian endpoint ini tidak dapat bootstrap Admin pertama ketika database kosong.
- Setelah Admin pertama disiapkan pada database walkthrough, Admin dapat membuat akun Kasir melalui `POST /api/pegawai`, dengan `peran: "kasir"`, password mentah hanya dikirim melalui request autentikasi TLS/loopback pada proses lokal, serta `aktif: true`. API akan melakukan hashing sendiri.
- Untuk Admin pertama tanpa perubahan API, cara yang memungkinkan adalah direct seed terbatas pada DB walkthrough setelah schema diverifikasi: hasilkan salt/hash kompatibel menggunakan implementasi teruji yang sama parameternya, lalu simpan hanya hash. Alternatif lebih aman secara konsistensi adalah alat seed satu-kali yang memanggil encoder API, tetapi saat ini API tidak menyediakan fungsi CLI/public yang sesuai dan scope audit melarang membuat/menjalankan alat tersebut.

## Rekomendasi prosedur aman

1. Pastikan schema yang disetujui diterapkan hanya ke database walkthrough baru dan pemeriksaan target memastikan port, datadir, serta nama DB tepat.
2. Buat Admin pertama satu kali dengan username baru yang dipilih khusus walkthrough, role `admin`, aktif, dan hash yang kompatibel. Jangan buat hash dari password produksi.
3. Verifikasi login Admin pada API yang diarahkan eksplisit ke DB walkthrough.
4. Buat Kasir melalui endpoint pegawai terotorisasi Admin, sehingga API menangani hashing Kasir.
5. Jangan menyimpan password mentah di file SQL, script, command line, log, atau source. Jika perlu menyampaikan password uji kepada pengguna, hasilkan khusus untuk test dan sampaikan melalui kanal yang sesuai; jangan pernah mencetak hash.
6. Jangan membuat transaksi saat walkthrough baca saja. Kategori/produk dapat disiapkan sebagai data uji terpisah bila halaman kasir perlu menampilkan katalog.

## Risiko dan pengamanan

- Direct seed harus cocok tepat dengan format hash API; parameter atau urutan Base64 yang keliru membuat login gagal.
- Username harus unik di database target. Gunakan prefiks walkthrough dan hentikan bila username sudah ada, jangan menimpa.
- Role salah kapitalisasi berpotensi menyebabkan otorisasi gagal; API menormalisasi input pegawai menjadi lowercase dan mengizinkan `admin`/`kasir`.
- Akun tidak aktif tidak bisa dipakai login. Pastikan `aktif=TRUE`.
- API tidak memiliki bootstrap Admin; jangan melemahkan SecurityConfig untuk mengatasinya.
- Jangan menjalankan API dengan datasource default `localhost:3306/sistem_informasi_warkop`. Gunakan konfigurasi proses walkthrough yang terverifikasi.
- Jangan menggunakan akun DB `root` sebagai datasource runtime API; buat user database khusus dengan akses minimum hanya pada database walkthrough.
- Audit ini statis. Tidak ada hash nyata dibuat, SQL dijalankan, server dinyalakan, akun dibuat, atau source API/Desktop diubah.
