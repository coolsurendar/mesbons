# Mes Bons

Personal Android app to keep BoursoBank vouchers (bons d'achat, e-cartes cadeaux, CinéCartes) in one place,
track what's left on them, and get reminded before they expire.

## What it does

- **Import a voucher PDF**: share it to *Mes Bons* from Gmail, Files or Downloads (or *Add → Import PDF*).
  The brand, value (€ or number of tickets), expiry date, code, PIN, barcode/QR and balance-check link are read
  from the PDF; you check them and save. The original PDF is kept in the app.
- **Scan** a paper voucher's barcode/QR, or **enter one manually**.
- **List** sorted by expiry with colour badges (green, orange ≤ 30 days, red ≤ 7 days) and the total available.
- **Show at checkout**: full-screen barcode + code + PIN, screen at max brightness.
- **Record a use / Set balance / Check balance online / Mark as fully used**, with a usage history.
- **Reminders** at 30, 7, 1 and 0 days before expiry (checked daily around 09:00 and whenever the app opens).

Data is stored only on the phone for now (Phase 1). Sharing between both phones (Firebase) is Phase 3.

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
| `data/` | Room entities (`Voucher`, `Usage`), DAO, repository, PDF storage |
| `reminder/ExpiryReminders.kt` | WorkManager daily check + notifications |
| `ui/` | Compose screens: list, detail, edit, checkout |
