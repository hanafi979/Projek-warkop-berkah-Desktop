# Design system: Warkop Sedulur

Gaya: hangat, krem dan hijau tua, tenang, mudah dibaca di kasir.

## Token

```css
:root {
  --font-body: Manrope, ui-sans-serif, system-ui, sans-serif;
  --font-display: "Plus Jakarta Sans", ui-sans-serif, system-ui, sans-serif;
  --font-mono: ui-monospace, SFMono-Regular, Menlo, monospace;

  --background: #F7F2EA;  --surface: #FFFDF9;  --raised: #F2EBE0;  --muted: #EDE4D6;
  --text: #2B231C;        --text-muted: #6E6156;
  --border: #E3D9CA;      --border-strong: #CBBCA7;
  --primary: #2F4A3A;     --primary-hover: #253C2F;  --on-primary: #F8F4EC;  --primary-soft: #E2EAE1;
  --accent: #E8A33C;      --accent-soft: #FBEBD1;    --on-accent: #2B231C;   --focus: #B4762A;
  --success: #2F6B4F;     --success-soft: #DFEFE3;
  --danger: #A63A2E;      --danger-soft: #F8E1DC;

  --space-1: 4px; --space-2: 8px; --space-3: 12px; --space-4: 16px; --space-5: 20px; --space-6: 24px; --space-8: 32px; --space-10: 40px;
  --radius-sm: 6px; --radius-control: 10px; --radius-card: 14px; --radius-panel: 20px; --radius-pill: 999px;
}
/* Dark mode: prefers-color-scheme: dark, atau [data-theme="dark"] */
:root[data-theme="dark"] {
  --background: #1B1712; --surface: #241F19; --raised: #2D261F; --muted: #372F26;
  --text: #F1E9DC; --text-muted: #B3A692; --border: #3A3228; --border-strong: #54483A;
  --primary: #7FAE8F; --primary-hover: #92BDA1; --on-primary: #14201A; --primary-soft: #26352C;
  --accent-soft: #3A2E17; --focus: #E8A33C;
  --success: #6FBF94; --success-soft: #1F3328; --danger: #E58A7D; --danger-soft: #3B211D;
}
```

Font dimuat dari Google Fonts: Manrope 400-700, Plus Jakarta Sans 500-800.

## Tipografi
Caption 12px, body-sm 13px, body 15px, heading-sm 19px, heading-md 24px, heading-lg 32px. Judul pakai `--font-display` (bold), angka pakai `font-variant-numeric: tabular-nums`.

## Layout
- Shell: sidebar 232px (sticky) + konten. Di bawah 1024px sidebar jadi drawer (`<dialog>`) lewat tombol menu.
- Konten maksimal 1600px, padding 20px (16px di layar kecil). Grid 12 kolom, gap 20px: daftar 8 kolom + panel 4 kolom, jadi 1 kolom di bawah 1024px.
- Header: judul halaman, chip tanggal, avatar kasir.

## Komponen
- **Panel**: surface, border 1px, radius 20px.
- **Chip filter**: pill, aktif = bg primary + teks on-primary.
- **Tombol**: radius 10px; `primary` (hijau tua), `outline`, `danger` (outline merah).
- **Badge**: pill kecil; variasi ok (hijau), batal/habis (merah), andalan (aksen), metode (primary-soft).
- **Kartu menu**: border 14px radius, badge qty saat ada di keranjang, `aria-disabled` + opacity untuk menu habis.
- **Switch** tersedia/habis, **meter** (progress bar 8px), **bar chart** (batang primary, puncak = accent).
- **Dialog**: radius 20px, animasi masuk 160ms (nonaktif bila reduced-motion).
- Fokus: outline 2px `--focus`, offset 2px. Transisi 120ms.
