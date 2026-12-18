# PRD: Kasir Warkop Sedulur

> Catatan: dokumen ini disusun dari prototype yang sudah jadi (link DesainPakeAI tidak memuat PRD asli). Anggap sebagai spesifikasi perilaku prototype. Jika ada PRD asli, PRD asli yang menang.

## Tujuan
Membantu kasir warung kopi mencatat pesanan dengan cepat, menerima pembayaran tunai atau QRIS, melihat riwayat, mengelola menu, dan membaca laporan penjualan sederhana.

## Pengguna
Kasir (shift siang, contoh: Rina) dan pemilik warkop.

## Halaman

### 1. Kasir (`/kasir`)
- Cari menu, filter kategori (Semua, Kopi, Dingin, Hangat, Makanan, Rokok & snack).
- Klik kartu menu menambah 1 ke pesanan. Menu `available=false` tidak bisa ditambah dan berlabel "Habis".
- Pesanan: ubah qty (minimum 1), catatan per item, hapus item, Kosongkan, pilih Dine-in/Bungkus, diskon (Rp).
- Total = subtotal − diskon. Diskon dibatasi maksimal sebesar subtotal.
- Bayar: pilih Tunai atau QRIS. Tunai: input uang diterima, tombol Uang pas dan nominal cepat (50rb, 100rb, 150rb, 200rb yang ≥ total), tampil kembalian atau "Uang kurang". "Tandai lunas" aktif hanya jika uang ≥ total. QRIS: tandai lunas manual.
- Setelah lunas: tampil struk, pesanan dikosongkan, nomor pesanan naik satu.

### 2. Riwayat (`/riwayat`)
- Tab Hari ini / Kemarin, filter metode (Semua, Tunai, QRIS), cari nomor struk atau nama menu.
- Daftar: nomor, jam, layanan, ringkasan item, metode, status, total.
- Klik baris membuka detail struk. Transaksi lunas bisa dibatalkan (status jadi "batal", total dicoret).

### 3. Kelola menu (`/menu`)
- Ringkasan: total, tersedia, habis. Cari dan filter kategori.
- Tambah dan ubah menu (nama, kategori, harga, tandai andalan). Validasi: nama wajib dan unik, harga > 0.
- Switch tersedia/habis. Hapus dengan dialog konfirmasi (riwayat lama tidak berubah).

### 4. Laporan (`/laporan`)
- Periode Hari ini (omzet per jam, 07-14) atau 7 hari terakhir (omzet per hari).
- Kartu: Omzet, Transaksi lunas, Rata-rata per transaksi, Item terjual.
- Grafik batang (puncak diberi warna aksen), porsi Tunai vs QRIS, 5 menu terlaris.

## Model data
```ts
MenuItem   { id, name, category, price, tags: string[], sold: number, available: boolean }
CartLine   { menuId, qty, note }
Transaction{ no, time, service: 'Dine-in'|'Bungkus', method: 'tunai'|'qris',
             discount, status: 'lunas'|'batal',
             lines: { name, price, qty }[] }   // nama dan harga disimpan sebagai snapshot
```
Kategori: Kopi, Minuman dingin, Minuman hangat, Makanan, Rokok & snack.

## Aturan bisnis
1. Transaksi `batal` tidak dihitung di omzet, jumlah transaksi, atau menu terlaris.
2. Menu yang dihapus atau diubah tidak mengubah transaksi lama (snapshot).
3. Pembayaran lunas menambah `sold` pada tiap menu sebesar qty.
4. Perubahan ketersediaan di Kelola menu langsung berlaku di Kasir.
5. Nomor pesanan berurutan per hari, format `#001`.

## Di luar cakupan prototype
Login dan peran, pencetakan struk, integrasi QRIS sungguhan, stok per bahan, penyimpanan permanen. Data contoh (transaksi, angka 7 hari, rasio Tunai/QRIS 58/42 pada periode 7 hari) harus diganti data nyata.

## Kriteria penerimaan
- [ ] Empat route berfungsi, nav menandai halaman aktif, drawer berfungsi di layar kecil.
- [ ] Alur Kasir: tambah item, ubah qty/catatan, diskon, bayar tunai dan QRIS, struk muncul.
- [ ] Transaksi dari Kasir muncul di Riwayat dan terhitung di Laporan.
- [ ] Pembatalan di Riwayat mengurangi omzet di Laporan.
- [ ] CRUD menu dan switch tersedia/habis berpengaruh ke Kasir.
- [ ] Semua warna dan spacing memakai token; dark mode terbaca.
- [ ] Navigasi keyboard dan fokus terlihat di semua kontrol.
