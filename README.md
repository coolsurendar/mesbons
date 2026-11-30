# Mes Bons

Personal Android app to keep BoursoBank vouchers (bons d'achat, e-cartes cadeaux, CinéCartes) and purchase
receipts in one place, track what's left on vouchers and warranties, and get reminded before they expire.

## What it does

- **Import a voucher PDF**: share it to *Mes Bons* from Gmail, Files or Downloads (or *Add → Import PDF*).
  The brand, value (€ or number of tickets), expiry date, code, PIN, barcode/QR and balance-check link are read
  from the PDF; you check them and save. The original PDF is kept in the app.
- **Scan** a paper voucher's barcode/QR, or **enter one manually**.
- **List** sorted by expiry with colour badges (green, orange ≤ 30 days, red ≤ 7 days) and the total available.
- **Show at checkout**: full-screen barcode + code + PIN, screen at max brightness.
- **Record a use / Set balance / Check balance online / Mark as fully used**, with a usage history.
- **Reminders** at 30, 7, 1 and 0 days before expiry (checked daily around 09:00 and whenever the app opens).

### Receipts tab

- **Scan** a paper receipt with Google's document scanner (auto-crop, several pages), **choose photos** you
  already took, **share photos** to the app, or **import a PDF invoice** (Amazon, Fnac, Darty...).
- Store, purchase date and total are read on the phone (ML Kit text recognition / PDF text) to prefill the form.
- Warranty presets (2 years = French legal conformity guarantee, the default) and return-window presets.
- Reminders 30 and 7 days before a warranty ends, and 3 days before / on the last return day.
- Search, filters (under warranty, can return, ended, archived), full-screen zoomable photos.
- **Share as PDF** for after-sales service; archive instead of deleting.

A PDF shared to the app is classified automatically: a voucher if it has a code and value/expiry, otherwise a receipt.

### Backup

Settings (gear icon) → Backup: one zip with the database, voucher PDFs and receipt photos, saved wherever you
choose (e.g. Google Drive); restore it on a new phone. Data is otherwise stored only on the phone; sharing between
both phones (Firebase) is planned.

## Build

Requires JDK 17 and the Android SDK (installed via Homebrew at `/opt/homebrew/share/android-commandlinetools`).

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew testDebugUnitTest assembleRelease
```

The installable APK is `app/build/outputs/apk/release/app-release.apk` (signed with the local debug key —
fine for sideloading on our own phones; keep the same machine/key so updates install over the old version).

## Install on the phones

Either:

1. **USB**: enable *Developer options → USB debugging* on the phone, plug it in, then
   `adb install -r app/build/outputs/apk/release/app-release.apk`
   (`adb` is in `/opt/homebrew/share/android-commandlinetools/platform-tools/`).
2. **Quick Share / Google Drive**: send the APK to the phone, open it, and allow
   *Install unknown apps* for the app you opened it from.

On first launch, allow notifications. On Samsung, also set *Settings → Apps → Mes Bons → Battery → Unrestricted*
so the daily reminder isn't delayed.

## Code map

| Path | What |
|---|---|
| `importer/VoucherTextParser.kt` | Pure-Kotlin parser for the PDF text (unit-tested) |
| `importer/PdfVoucherImporter.kt` | PDF text + links (PdfBox), barcode detection (ML Kit) |
| `importer/BrandLogos.kt` | Brand logos cropped from the voucher PDF |
| `importer/ReceiptTextParser.kt` | Store / date / total from receipt OCR or invoice text (unit-tested) |
| `importer/ReceiptImporter.kt` | Photos, scans and invoice PDFs → receipt drafts |
| `data/` | Room entities (`Voucher`, `Usage`, `Receipt`), DAOs, repositories, file storage |
| `reminder/ExpiryReminders.kt` | WorkManager daily check + notifications (vouchers, warranties, returns) |
| `backup/BackupManager.kt` | Zip export / restore of all data |
| `ui/` | Compose screens: vouchers (list, detail, edit, checkout), receipts, backup settings |

## Documentation

- [Architecture](docs/ARCHITECTURE.md): stack, data model, import / reminder / backup flows
- [Decisions](docs/DECISIONS.md): why things are built the way they are, and lessons learned
- [Testing](docs/TESTING.md): unit tests and manual checks
- [Roadmap](docs/ROADMAP.md): sync, Play Store publishing, ideas
- [Changelog](CHANGELOG.md)
