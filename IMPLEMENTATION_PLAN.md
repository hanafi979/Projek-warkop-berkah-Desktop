# Implementation Plan — Redesign UI/UX WARUNG KOPI BERKAH

Status: **audit and mapping only; source implementation has not started**  
Reference handoff: `design-reference/kasir-warkop-handoff/` (`PRD.md`, `DESIGN.md`, `AGENTS.md`, `prototype/kasir-warkop.html`)

## 1. Guardrails and decisions

- Official application/business name is **Warung Kopi Berkah**. Remove the prototype name “Warkop Sedulur” from all visual identity. Product names and transaction data remain API supplied.
- Target remains Java Swing. Prototype HTML/CSS/JavaScript is a behavior and visual reference only; do not embed it in WebView or port its mock state/data.
- Preserve `ApiClient`, JWT login/refresh/logout, `AuthSessionManager`, `RoleAccess`, `MainFrame` CardLayout navigation, REST contract, backend, database, and current transaction semantics.
- Keep all existing application pages, including Dashboard, Kategori, Pegawai, and Pesanan Belum Dibayar, which do not have a prototype route. Restyle them consistently; do not remove or weaken access rules.
- Do not implement a visual control that implies persisted behavior when the current API cannot store or perform it. API/database changes require a separate reviewed decision.
- Prototype sample products, daily transactions, hourly/weekly totals, 58/42 payment ratio, user “Rina”, date, sequence numbers, and sales counts are mock values. None are valid product/app data.
- Local `AGENTS.md` contains generic web-router/HTML icon-library directions. The explicit project requirement to adapt to Swing takes precedence: use Swing layouts, `CardLayout`, and native/custom Swing icons; no React, WebView, or unused web dependencies.

## 2. Current architecture audited

### Desktop

- Entry point: `SistemInformasiWarkopDesktop`; installs `UiTheme`, attempts session restore, then opens `LoginFrame` or `MainFrame`.
- `LoginFrame` performs asynchronous login through `ApiClient`. `AuthSessionManager` retains access/refresh token and user ID/name/role; Desktop session credential store is separate from business data.
- `MainFrame` owns `CardLayout`, role-filtered sidebar via `RoleAccess.visibleSections`, API health status, and active-page auto-refresh (10 seconds). Cashier sees Dashboard, Produk, Kategori, Penjualan, Pesanan Belum Dibayar, Riwayat Transaksi; Admin additionally sees Pegawai and Laporan.
- Existing pages: `DashboardPanel`, `ProdukPanel`, `KategoriPanel`, `PegawaiPanel`, `PenjualanPanel`, `PesananBelumDibayarPanel`, `RiwayatTransaksiPanel`, `LaporanPendapatanPanel`. `DetailPesananDialog` provides transaction detail.
- `UiTheme` centralizes current light palette, component styling, JTable formatting, dialog styling, and responsive grid helpers. Several panels already use scroll panes/responsive layouts; Dashboard has adaptive statistic cards and a custom chart. The current theme is a single fixed light palette; prototype dark tokens are not currently implemented.
- Calls are asynchronous through `CompletableFuture`/`SwingUtilities.invokeLater`; the redesign must keep network work off the EDT and retain generation/in-flight safeguards and user state.

### API and data model

- API layers are Spring MVC controllers → services → repositories/JPA entities. Desktop only calls REST; it does not open JDBC/database connections.
- Product fields in API: `idProduk`, `idKategori`, `namaKategori`, `namaProduk`, `harga`, `stok`, `aktif`. No image, tag/featured, or stored sold-count property.
- Sale request fields: `idPegawai`, `metode`, `detail[]` with `idProduk` and `kuantitas`. Authenticated JWT principal is authoritative for employee identity. API calculates total from current product price, validates active/stocks, decrements stock, creates detail snapshot for unit price/subtotal, and stores payment amount equal to total.
- Sale response contains `idPenjualan`, employee ID/name, sale timestamp, total, status, details (`idProduk`, `namaProduk`, quantity, unit price, subtotal), and nullable payment (method, amount, payment timestamp). Sale-detail name comes from the related current product entity; a historical product-name snapshot is not represented in this response.
- API transaction states are `selesai`, `menunggu_pembayaran`, and `dibatalkan`. Cancellation endpoint is for pending/unpaid orders and restores stock; no endpoint to void/refund a completed/paid sale was found.
- Revenue API uses payment date and completed sales. Daily endpoint returns summary metrics; monthly endpoint additionally returns daily totals (including zero days). Neither report endpoint returns hourly buckets or top-selling products. `GET /api/penjualan` returns all sale records with details/payment and can support client aggregation, but it is unpaged in the audited contract.

## 3. Prototype-to-Swing mapping and API capability

| Prototype page/component | Existing Swing target | API / data source | Capability and adaptation |
|---|---|---|---|
| Global shell: 232px sidebar, active navigation, header date, user avatar | `MainFrame`, `RoleAccess`, `AuthSessionManager` | Session identity; `GET /api/health` | Supported. Rebrand to Warung Kopi Berkah. Use actual logged-in name/role and current date; never hardcode “Rina”, shift, or API state. Preserve current role-specific menu. At narrow widths replace/compact sidebar with keyboard-accessible Swing drawer/toggle. |
| Kasir: search, category chips, menu cards, availability badge/quantity-in-cart | `PenjualanPanel`; reuse product/category data from `ApiClient` | `GET /api/produk`, `GET /api/kategori`; existing product search/category endpoints are also available | Search/category/card interaction is supported. Build cards from live API fields. Map unavailable to `aktif=false` or `stok=0`; preserve stock validation. No product images, `Andalan` tags, or `sold` field exist. Do not render fabricated images/tags/counts. Category labels must come from API rather than prototype constants. |
| Kasir: cart item, +/- quantity, remove, clear | `PenjualanPanel` cart state | `POST /api/penjualan` or `POST /api/penjualan/tertunda` | Supported for product ID and quantity; API revalidates stock. Keep cart in memory and preserve it on failed/unknown POST. Existing auto-refresh must not clear an active cart. |
| Kasir: Dine-in/Bungkus selector | No current field in `PenjualanRequest`, response, or `Penjualan` entity | None | **Unsupported for persistence.** Do not add a selector that appears recorded. Requires separate API/data-model decision if it is mandatory. |
| Kasir: per-line note | No note field in detail request/entity/response | None | **Unsupported for persistence.** Keep out of committed redesign until an API/schema approach is approved; local-only notes would be lost and would misrepresent the transaction. |
| Kasir: discount, subtotal and discounted total | Cart can calculate subtotal, but API request has no discount and API independently computes total from item prices | `POST /api/penjualan` computes full subtotal | Subtotal and total are supported; persisted discount is **not**. Do not apply client-only discount to payable total or claim it was charged. Discount requires API/data model and revenue/accounting review. |
| Kasir: pay dialog, cash received/quick amounts/change | `PenjualanPanel` checkout dialog | `POST /api/penjualan` with `metode` and detail | API supports Tunai and stores amount equal to sale total, not cash received/change. Cash input/change can only be a UI calculation unless contract is extended; label this clearly or omit. Do not store fictitious tender/change. |
| Kasir: QRIS instructions/manual paid confirmation | `PenjualanPanel` | `POST /api/penjualan` with QRIS; delayed payment via pending endpoint then confirm | Manual QRIS flow is supported. Must state cashier verifies funds manually; no gateway or automatic proof validation. |
| Kasir: successful receipt dialog and next order | Existing success dialog and `DetailPesananDialog` | POST response includes transaction, detail, and payment | A screen/dialog receipt summary is supported from real response. Physical printing is explicitly outside prototype scope and no printing mechanism exists; do not claim printed receipt. API IDs are database IDs, not guaranteed daily `#001` sequence. |
| Riwayat: today/yesterday, method chips, search number/menu | `RiwayatTransaksiPanel` | `GET /api/penjualan` returns sale details/payment | Supported by client-side filtering over returned records; use actual sale ID and payment method. Use payment timestamp for completed sales and sale timestamp for pending/cancelled status. No server-side paging/filter endpoint found; performance risk as history grows. |
| Riwayat: row summary and detail receipt | `RiwayatTransaksiPanel`, `DetailPesananDialog` | `GET /api/penjualan`, `GET /api/penjualan/{id}` | Supported. Render real detail names/quantities/prices and null-safe payment/status. Preserve existing filters/sorting and loading/error/empty behavior. |
| Riwayat: cancel paid transaction, mark `batal` | No matching Swing action/API operation | API only `POST /api/penjualan/{id}/pembatalan` for pending orders | **Unsupported and unsafe to imitate.** Keep completed sales immutable in UI. Existing pending cancellation remains in Pesanan Belum Dibayar. A paid-sale void requires backend policy, stock/payment reversal, audit behavior, and possibly schema work, separately reviewed. |
| Kelola menu: summary total/available/out, search/category, list/card, edit/delete, availability switch | `ProdukPanel` | `GET/POST/PUT/DELETE /api/produk`, `GET /api/kategori` | CRUD, price, stock, category, active flag, search are supported; admin CRUD and cashier read-only remain. Replace summary “sold” with a real calculation only if derived from actual sale details; do not use prototype counts. “Featured” is unsupported because product DTO has no tag field. Delete may be rejected if referenced; retain API error messaging. |
| Kelola menu: create/edit validation | Existing `ProdukPanel` forms | POST/PUT product request | Supported fields: name, category, price, stock, active. Existing uniqueness validation must match API behavior; the audited API validates name/price/stock/category/active but no `featured` flag. |
| Laporan: daily/hourly and 7-day bar chart | `LaporanPendapatanPanel`, `DashboardPanel` chart | `GET /api/laporan/pendapatan/harian?tanggal=...`; monthly endpoint; `GET /api/penjualan` | Summary metrics and monthly daily recap are directly supported. Hourly buckets and rolling 7-day report are not dedicated endpoints. They can be derived from complete sale responses using `pembayaran.tanggalPembayaran` and `status=selesai`, but GET all is unpaged and may grow costly. Keep API summary as source of truth for totals; do not use mock figures or derive income from sale timestamp. If scale/data completeness is inadequate, request a purpose-built API endpoint before implementing. |
| Laporan: payment mix and top five products | `LaporanPendapatanPanel` already loads report and sale details | Report summary includes `totalTunai`/`totalQris`; sale response includes detail | Payment amounts are supported directly by report API. Top items can be aggregated from actual details of completed paid sales for the chosen period; no top-products endpoint exists. Ensure each sale counts once and use payment time. |
| Admin Dashboard: metric cards, chart, recent transactions | Existing `DashboardPanel` | `GET /api/dashboard/summary`; `GET /api/penjualan` for details | Preserve the existing API summary and responsive chart/cards. Dashboard summary’s latest-sales DTO lacks detail names, so current extra transaction fetch is used to show product summaries; keep async/stale-result protections and prevent unnecessary duplicate loads. |
| Categories (not a prototype route) | `KategoriPanel` | `GET/POST/PUT/DELETE /api/kategori` | Keep as an existing Admin-managed page and restyle. Cashier retains read-only access. Category description is supported. |
| Employees (not a prototype route) | `PegawaiPanel` | `/api/pegawai` CRUD; Admin-only per API security | Keep Admin-only; never show password in UI or redesign it into cashier navigation. Use session employee identity in header only. |
| Pending orders (not a prototype route) | `PesananBelumDibayarPanel` | `GET /api/penjualan/menunggu-pembayaran`; POST payment/cancel endpoints | Preserve existing behavior and restyle consistently. Cancellation is only pending-order cancellation; it restores stock per backend. |
| Login (outside prototype scope) | `LoginFrame`, `ApiClient`, session manager | `POST /api/auth/login`, refresh, logout | Preserve authentication/session flow. Rebrand text and apply shared tokens/focus styling without changing token/session logic. |
| Global dialogs, loading/empty/error, keyboard focus | `UiTheme`, existing panel dialogs and status labels | Existing API errors and async states | Standardize panels, buttons, badges, focus, modal sizing, and loading/error/empty feedback. Maintain keyboard operation and reduce animation/motion where Swing supports it. |

## 4. Design system adaptation for Swing

- Centralize palette values from `DESIGN.md`: light background `#F7F2EA`, surface `#FFFDF9`, raised/muted surfaces, text/muted/borders, primary/hover/on-primary, soft primary, accent, success, and danger. Map radius/spacing to consistent Swing borders/insets (6/10/14/20px radius equivalents and 4–40px spacing scale).
- Implement theme-aware reusable styles in `UiTheme`; avoid scattered literal colors. Since Swing controls retain colors/renderers after creation, dark/light changes must update/rebuild relevant component trees and table renderers rather than only changing `UIManager` defaults.
- Preserve dark palette defined in handoff. Decide implementation as an explicit UI preference and persist locally only (e.g. `Preferences`); no database/API storage. Provide visible focus and keyboard states.
- Use `Segoe UI` or logical Java font fallback because Manrope/Plus Jakarta are web-hosted fonts and cannot be assumed installed offline. Keep display/body hierarchy via weight and size; use tabular numeric presentation where available.
- Use Swing `Icon` drawing/custom Java2D icon painter for the prototype’s simple Lucide-like symbols; do not bring a JavaScript icon package or copy HTML into the app. Icons need text alternatives/tooltips where appropriate.
- Build responsive layout with `BorderLayout`, `GridBagLayout`, `BoxLayout`, `CardLayout`, scroll panes and custom adaptive layout where needed. Keep cart/catalog state independent of panel redraw and auto-refresh.

## 5. Reusable Swing components proposed

1. `CoffeeComponents` (or equivalent small helper): themed buttons, filter chips, badges, bordered panels, feedback/empty state, spacing and card borders.
2. `CoffeeIcon` / `CoffeeIcons`: lightweight Java2D icons for cup, receipt, search, chart, payment, add/remove; no new dependency.
3. `MenuProductCard`: product name, API price, category/active/stock state, cart quantity badge, click/add semantics, accessible keyboard focus.
4. `ResponsiveMenuGrid`: card columns based on available width, single column on narrow content, vertical scrolling.
5. `CartLinePanel`: item name, unit price, quantity controls, subtotal and removal. Notes remain absent unless API supports them.
6. Shared dialog/form utilities in `UiTheme` or `CoffeeComponents` so existing CRUD and detail dialogs share typography, insets, buttons, and screen fit.

Only create a helper when it is reused across pages; avoid a general component framework.

## 6. Planned source/test files

### Desktop production files likely to change

- `src/main/java/com/warkop/desktop/UiTheme.java` — design tokens, light/dark palette application, shared styles, table/card/button/focus treatment, reusable responsive helpers.
- `src/main/java/com/warkop/desktop/MainFrame.java` — brand, shell/header, adaptive sidebar/drawer, actual session identity/date, consistent page navigation; keep `RoleAccess` checks and auto-refresh lifecycle.
- `src/main/java/com/warkop/desktop/LoginFrame.java` — official identity and visual treatment; no auth behavior changes.
- `src/main/java/com/warkop/desktop/PenjualanPanel.java` — primary catalog/card + cart redesign using current API fields and supported checkout only.
- `src/main/java/com/warkop/desktop/ProdukPanel.java` — prototype-inspired menu management while retaining stock/category/active fields and admin restrictions.
- `src/main/java/com/warkop/desktop/RiwayatTransaksiPanel.java` — visual filters/list/detail updates without unsupported paid-sale cancellation.
- `src/main/java/com/warkop/desktop/LaporanPendapatanPanel.java` — report composition and real-data chart/ranking visualization; preserve source-of-truth and date semantics.
- `src/main/java/com/warkop/desktop/DashboardPanel.java` — shared theme/branding treatment while keeping existing metrics, chart, and latest transaction behavior.
- `src/main/java/com/warkop/desktop/KategoriPanel.java`, `PegawaiPanel.java`, `PesananBelumDibayarPanel.java`, `DetailPesananDialog.java` — shared visual consistency and responsive dialog/page sizing without behavior changes.
- `src/main/java/com/warkop/desktop/SistemInformasiWarkopDesktop.java` — only if required to initialize theme preference; avoid auth/startup changes.

### Proposed new Desktop helpers

- `CoffeeIcons.java`
- `MenuProductCard.java`
- `ResponsiveMenuGrid.java` (only if `UiTheme` layout helpers cannot cleanly cover this)
- `CartLinePanel.java` (only if useful for multiple item rows and testability)

No `ApiClient` or DTO change is planned for the first UI-only phase. If the approved scope later includes persistence of unsupported PRD fields, that would need a separate API/database design and approval first.

### Tests likely to update/add

- Update existing `PenjualanPanelTest`, `ProdukPanelTableLayoutTest`, `RiwayatTransaksiPanelTest`, `LaporanPendapatanPanelTest`, `DashboardPanelTest`, `ResponsiveLayoutTest`, `UiThemeTableAlignmentTest`, and `RoleAccessTest` only for new presentation while retaining existing assertions on behavior/security.
- Add focused tests for adaptive menu grid/card availability, no mock menu/transaction data, theme tokens/rendering in light/dark modes, accessible actions/focus where testable, and payment payload compatibility (only existing fields; no discount/service/note sent).
- Keep existing `ApiClient*` HTTP contract tests unchanged unless implementation unexpectedly needs an existing method.

## 7. Phased implementation and verification

1. **Foundation and visual tokens:** rework `UiTheme`, typography, buttons, panels, icons, tables, dialog defaults and theme update strategy. Test colors/state contrast and existing table alignment.
2. **Application shell and identity:** rebrand `LoginFrame`/`MainFrame`, build compact/drawer navigation, actual date/session name/role header; test `RoleAccess`, resize behavior and logout/session callbacks.
3. **Cashier first:** responsive searchable/category-filtered menu cards beside cart; preserve product data, stock guards, cart state, payment confirmation, single POST/no retry, error retention and receipt summary. Omit unsupported service, note, discount persistence, and cash tender recording; surface these as product/API decisions instead of fake controls.
4. **Menu management and existing admin pages:** redesign ProdukPanel and align Kategori/Pegawai/Pesanan pages; preserve admin-only mutations and cashier visibility.
5. **Riwayat and transaction detail:** visually align row list, actual filters, status/method badges and details; do not add unsupported paid cancellation.
6. **Reports and dashboard:** redesign cards/charts from API values, preserve payment-date and completed-only semantics. Derive hourly/top-item views only from real complete API records; assess unpaged history performance before committing to this approach. If unacceptable, stop for an API endpoint proposal rather than fabricate/approximate.
7. **Regression and responsive review:** full Desktop automated suite; test API request contracts with local HTTP tests; manual Swing review at 1280×720, 1366×768, 1600×900, 1920×1080 and Windows scaling 100/125/150% where available. Verify Admin/Kasir navigation and operations, loading/error/empty states, auto-refresh not clearing user/cart state, login/session restore/logout. Do not claim physical DPI/resolution testing unless actually performed.

## 8. Main risks and controls

- **Unsupported POS concepts:** dine-in/bungkus, item notes, discount persistence, actual cash tender/change, menu featured state, and paid-sale cancellation are absent from current API/model. Keep them out of a production behavior claim until separately approved and modeled.
- **Sales cancellation:** marking a completed transaction cancelled in only the UI would corrupt revenue, payment, and stock. Never do it client-side.
- **History/report scale:** client filtering/aggregation over `GET /api/penjualan` currently requires all rows. Keep requests bounded in count, avoid duplicate calls, and evaluate expected growth; an API period/aggregation endpoint may be needed later.
- **Product history snapshots:** API detail response’s `namaProduk` is read through the current product relation, while historical unit price/subtotal are stored. Rename/delete can therefore affect historical display or be blocked by FK. Do not claim prototype snapshot-name behavior until backend confirms it or adds a snapshot field.
- **Auto-refresh and cart:** current active-page timer is 10 seconds. Catalog refresh must not rebuild/clear cart or overwrite search/filter/selection; no refresh during sale in progress.
- **Role regression:** cashier must remain without Pegawai and Laporan, and all CRUD actions remain guarded; menu visibility alone is not authorization.
- **Theme regressions:** Swing `UIManager` does not update all existing custom component state. Reapply theme to custom renderers/buttons and test hover/pressed/disabled/focus/selected states.
- **Brand consistency:** update app title, login, sidebar, page headings/headers, and receipt/detail branding to Warung Kopi Berkah. Do not rename API/package/database artifacts or confuse them with the business label.
- **Data integrity:** do not use prototype data or mutate production/test database in UI tests. Use mocks/local HTTP servers for Desktop automated tests.

## 9. Approval gates and unresolved product decisions

Before the cashier acceptance criteria can match the prototype completely, decide whether to extend backend contract/storage for:

1. Dine-in/Bungkus service type.
2. Per-item note.
3. Discount amount and revenue semantics.
4. Cash amount received/change (if it must be retained for reconciliation).
5. Product featured/tags and historical product-name snapshot.
6. Completed-sale reversal/void policy, including stock and payment accounting.

The current UI-only plan can deliver the layout and supported flows while explicitly omitting these unsupported behaviors. If they are mandatory, approve a separate API/database change plan before coding them; do not silently add client-only state.

## 10. Completion conditions

- Swing app is recognizably adapted to the supplied prototype’s layout, color, component hierarchy, responsive behavior, and Indonesian wording, with official Warung Kopi Berkah identity.
- All displayed operational values come from the API and actual session; no prototype demo data remains in the app UI.
- Existing API contracts, JWT/session flow, role restrictions, transaction semantics, database schema, and Launcher integration remain intact unless a separate approved change is made.
- Every supported control has a real operation; unsupported prototype actions are not misleadingly presented as persisted.
- Automated Desktop tests pass; manual visual checks are reported only for sizes/scaling actually exercised.
