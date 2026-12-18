# Kasir Warkop (Warkop Sedulur): instruksi untuk coding agent

Aplikasi kasir warung kopi. Desain sudah final dalam bentuk prototype HTML satu file.
Tugasmu: bangun ulang aplikasinya di stack project ini, dengan tampilan dan perilaku yang sama.

## Urutan baca
1. `PRD.md`: apa yang dibangun, aturan bisnis, kriteria selesai
2. `DESIGN.md`: token warna, tipografi, spacing, komponen
3. `prototype/kasir-warkop.html`: acuan tampilan dan perilaku (buka di browser, baca source-nya)

## Aturan kerja
- Sesuaikan ke stack project ini (framework, router, styling). Jangan menyalin dependency yang tidak dipakai.
- Prototype memakai vanilla JS dengan hash route (`#kasir`, `#riwayat`, `#menu`, `#laporan`). Ganti dengan router bawaan stack.
- Semua warna, radius, spacing, dan font harus lewat token di `DESIGN.md` (CSS variables). Jangan hardcode.
- Ikon di prototype adalah SVG inline bergaya Lucide. Pakai library ikon Lucide dari stack, bukan menyalin path.
- Dark mode sudah ada di token. Pertahankan.
- State prototype (`K`, `TX`, `MENU`) hanya di memori. Pindahkan ke state management atau API/database sesuai project. Jangan menebak backend; tanyakan jika belum jelas.
- Data transaksi dan angka 7 hari di prototype adalah data contoh. Jangan dianggap data asli.
- Bahasa UI: Indonesia. Format uang: `Rp` + pemisah titik (`Intl.NumberFormat('id-ID')`).
- Aksesibilitas: fokus terlihat, label pada input, dialog memakai `<dialog>` atau setara, `prefers-reduced-motion` dihormati.

## Pemetaan halaman
| Route | Halaman | Fungsi di prototype |
| --- | --- | --- |
| `/kasir` | Kasir | `viewKasir`, `kGrid`, `kCart`, `kPayDialog`, `kConfirm` |
| `/riwayat` | Riwayat transaksi | `viewRiwayat`, `txList`, `txDialog` |
| `/menu` | Kelola menu | `viewMenu`, `menuList`, `menuForm`, `delDialog` |
| `/laporan` | Laporan penjualan | `viewLaporan`, `report` |

## Selesai jika
Semua kriteria di bagian "Kriteria penerimaan" pada `PRD.md` terpenuhi.
