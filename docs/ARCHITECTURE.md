# Architecture

Mes Bons is a single-module Android app (`app/`), written in Kotlin with Jetpack Compose. Everything runs on the
phone: there is no server, no account and no network call apart from the links the user opens and Google Play
services downloading the ML Kit models.

## Stack

| Area | Choice |
|---|---|
| Language / build | Kotlin 2.1, AGP 8.7, Gradle 8.11 wrapper, KSP, version catalog in `gradle/libs.versions.toml` |
| SDK | `minSdk 29` (Android 10), `targetSdk`/`compileSdk 35`, `arm64-v8a` only (both phones are 64-bit Samsung) |
| UI | Jetpack Compose, Material 3, Navigation Compose, custom indigo/violet theme with light and dark schemes |
| Storage | Room 2.6 (SQLite), files in the app's private `filesDir` |
| Background | WorkManager (daily reminder check) |
| PDF | PdfBox-Android (text, links, image positions) and the platform `PdfRenderer` (page rendering) |
| Vision | ML Kit: barcode scanning, GMS code scanner, document scanner, text recognition (Latin) |
| Barcodes | ZXing core, to draw the barcode/QR on the checkout screen |

Dependencies are wired by hand in `AppContainer` (`MesBonsApp.kt`); the app is too small to need Hilt or Koin.

## Package layout

```
fr.personal.mesbons
├── MesBonsApp.kt          Application: PdfBox init, AppContainer, notification channel, reminder scheduling,
│                          document-scanner prefetch, orphan-file cleanup
├── MainActivity.kt        Single activity (singleTop); forwards share/notification intents to the nav graph
├── data/                  Room entities, DAOs, database, repositories, file stores
├── importer/              PDF / image → draft objects (parsers are pure Kotlin and unit-tested)
├── reminder/              WorkManager worker, scheduler, notifications
├── backup/                Zip export and restore
└── ui/
    ├── AppNavigation.kt   Routes, home screen with the Vouchers / Receipts tabs, import + scanner launchers
    ├── list/ detail/ edit/ checkout/    Voucher screens
    ├── receipts/          Receipt list, detail, edit, photo viewer, shared helpers
    ├── settings/          Backup screen
    ├── common/            Formatting, expiry badges, brand colours/logos, barcode rendering
    └── theme/             Colours and typography
```

## Data model

Database `mes-bons.db`, Room version 2. Version 1 → 2 is an `AutoMigration` that added the `Receipt` table; the
exported schemas are in `app/schemas/` and must be committed with every schema change.

**Voucher**: brand, title, `valueType` (`AMOUNT` in cents or `UNITS`, e.g. cinema seats), initial and remaining
value, unit label, code, PIN, barcode format and value, expiry date, order reference, issuer, `balanceUrl` (a web
page or a `tel:` hotline), website and support URLs, notes, stored PDF file name, `markedUsed`,
`lastReminderDays`, `createdAt`.

**Usage**: one row per use or balance correction (voucher id, date, amount). `VoucherDao.applyUsage` inserts it
and updates the remaining value in one transaction.

**Receipt**: product, store, category, purchase date, price in cents, `warrantyEnd`, `returnBy`, notes,
`imageFiles` (list stored as newline-joined text), `pdfFileName`, `archived`, `lastWarrantyReminderDays`,
`lastReturnReminderDays`. Derived helpers: `title()`, `warrantyDaysLeft`, `returnDaysLeft`, `warrantyStatus`
(≤ 30 days = ending soon), `canStillReturn`.

Converters store `LocalDate` as epoch days.

### Files

| Folder (in `filesDir`) | Content |
|---|---|
| `pdfs/` | Original voucher PDFs, plus `<name>.logo.png` brand logos cropped from them |
| `receipts/` | Receipt photos (JPEG, longest edge ≤ 2400 px, quality 88) and invoice PDFs, UUID names |

Deleting a voucher or receipt deletes its files. On every start, receipt files that no receipt refers to and that
are older than 6 hours are removed (left over from an import interrupted by the app being killed).

## Main flows

### Importing a voucher PDF

1. A PDF arrives by *Share → Mes Bons*, *Open with*, or *Add → Import PDF*.
2. `PdfVoucherImporter` extracts the text and link annotations with PdfBox, renders the first page and looks for a
   barcode/QR with ML Kit.
3. `VoucherTextParser` (pure Kotlin) reads title, brand, amount or units, expiry, code, PIN, order number and the
   balance-check hotline, and classifies links as balance / website / support.
4. The result goes to the edit screen as a draft (`AppContainer.pendingImport`) for the user to check and save.

PDFs shared without context are classified automatically: a code plus an expiry or value means voucher,
otherwise receipt.

### Brand logos

The BoursoBank PDFs embed logos as JPEG 2000 images with soft masks, which Android cannot decode.
`BrandLogos` uses a PdfBox `PDFStreamEngine` (`ImageLocator`) to find where each image is drawn, crops that
rectangle from the rendered page, and caches it as a PNG next to the PDF. `BrandLogo` (UI) checks whether the
crop's edges are plain to decide between a light tile and a dark/brand-coloured one; vouchers without a PDF fall
back to a coloured monogram.

### Receipts

- **Scan** uses Google's document scanner (auto-crop, several pages). The module is prefetched at app start with
  `ModuleInstall` so it also works offline in a shop.
- **Photos** come from the system photo picker or from *Share* (single or multiple images).
- **Invoice PDFs** keep the PDF and render its first page as the cover image.
- `ReceiptImporter` runs ML Kit text recognition on the first image (or uses the PDF text), then
  `ReceiptTextParser` guesses the store (known-store list matched on letters only, so OCR noise such as
  "BOUL.ANGER" still matches), the purchase date (prefers dates next to a "Date" label, ignores future dates) and
  the total (ranked labels such as *net à payer* and *total TTC*; never sous-total, HT or TVA; else the largest
  amount).
- The edit screen tracks photos added and removed during editing and deletes unsaved ones if the user leaves.
- *Share as PDF* sends the original PDF, or builds one from the photos with `PdfDocument`, through a
  `FileProvider` (`<applicationId>.files`, `cache/shared/`).

### Balance checks

The brands have no public API, and the Leroy Merlin balance page blocks automated requests (HTTP 403), so balances
cannot be read automatically. Instead *Check balance* copies the code, opens the brand's page (or dials the hotline
for `tel:` URLs) and, when the user comes back to the app, asks "What balance did you see?". After *Show at
checkout* the app asks how much was spent.

### Reminders

`ReminderScheduler` enqueues a daily periodic job aimed at 09:00 (`KEEP`) plus a one-time run on every app start
(`REPLACE`), because Samsung's battery management can delay periodic work. `ExpiryReminderWorker` checks:

| What | Thresholds (days left) |
|---|---|
| Voucher expiry | 30, 7, 1, 0 |
| Warranty end | 30, 7 |
| Return window | 3, 0 |

`reminderThresholdFor` picks the smallest threshold already reached; the last one notified is stored on the row
(`lastReminderDays`, …) so each threshold fires once even though the check runs repeatedly. Notification ids are
the voucher id, or `1_000_000 + receipt id`; tapping one opens the matching detail screen.

### Backup and restore

`BackupManager.export` checkpoints the SQLite WAL and writes a zip with `database/mes-bons.db`, `pdfs/` and
`receipts/` to a location the user picks (Storage Access Framework, e.g. Google Drive). `restore` extracts to a
staging folder first, rejects entries that would escape it (zip-slip) and zips without a database, then closes the
database and replaces the files; the app must be restarted afterwards.

## Release build

`assembleRelease` is minified and resource-shrunk (R8). `proguard-rules.pro` keeps PdfBox/FontBox and silences
warnings for their optional JPEG 2000 and BouncyCastle dependencies. The APK is signed with the local debug key,
which is fine for sideloading on our own phones; updates install over the old version only if they are signed by
the same key, so build releases on the same Mac.
