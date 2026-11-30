# Testing

## Unit tests

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew testDebugUnitTest
```

| Test | Covers |
|---|---|
| `importer/VoucherTextParserTest` | Leroy Merlin (amount), Pathé (units), Fnac Darty (brand with `\|`, `tel:` balance), amount formats |
| `importer/ReceiptTextParserTest` | Store matching with OCR noise, date labels and future dates, total labels vs. sous-total/TVA |
| `reminder/ReminderThresholdTest` | Threshold selection and "fire once" logic |

14 tests, all passing at version 0.5.0. Test data uses made-up codes; never paste real voucher codes or PINs.

## Manual checks on the emulator

An Android 14 arm64 emulator with the Google Play image (AVD `mesbons`) was used, since ML Kit's scanner modules
need Play services.

Checked for 0.5.0:

- Import of the three real voucher PDFs (Leroy Merlin, Pathé, Fnac Darty): fields, barcode, logo.
- Upgrade from 0.4 to 0.5 keeps existing vouchers (Room migration 1 → 2).
- Receipt from a photo: OCR prefills store, date and total.
- Share a receipt as PDF.
- Warranty notification ("ends in 20 days") and tapping it opens the receipt.
- Backup export, then restore after clearing the app.

Not verified on the emulator: the document scanner (its module download failed with a network error there); it is
prefetched at start and should be checked on a real phone.

After testing with real PDFs, uninstall the app and wipe the emulator's user data.

## Before installing a new version on the phones

1. `./gradlew testDebugUnitTest assembleRelease`
2. Install over the previous version (same signing key) and check vouchers and receipts are still there.
3. Make a backup from *Settings → Backup* first if the database schema changed.
