# Changelog

Versions before 0.5.0 were sideloaded builds and are all in the first git commit; their split below is
reconstructed from the development history.

## 0.5.0 (2026-11-30)

Receipts and warranties.

- New **Receipts** tab: scan a paper receipt (Google document scanner), pick or share photos, or import a PDF
  invoice. Store, date and total are prefilled by on-device OCR.
- Warranty end and return-window dates with presets; reminders 30 and 7 days before a warranty ends and 3 days
  before / on the last return day.
- Search, filters (under warranty, can return, ended, archived), zoomable full-screen photos, archive.
- Share a receipt as PDF for after-sales service.
- PDFs shared to the app are sorted automatically into voucher or receipt.
- **Backup / restore** of all data as one zip (Settings → Backup).
- Database version 2 (adds the `Receipt` table, automatic migration).

## 0.4.0

Design pass.

- Custom theme (light and dark), new app icon and notification icon.
- Brand logos taken from the voucher PDF, monogram fallback with brand colours.
- Summary card with totals, filter chips with counts, progress bars, gift-card style detail header.

## 0.3.0

- Fnac / Darty vouchers: brand with `|` in the title, balance by phone (`tel:` link → *Call for balance*).

## 0.2.0

- *Check balance*: copies the code, opens the brand page, asks for the balance seen on return.
- After *Show at checkout*, asks how much was spent.
- Release build minified and limited to arm64 (≈ 18 MB).

## 0.1.0

First version.

- Import BoursoBank voucher PDFs (brand, value or units, expiry, code, PIN, barcode, links).
- Scan a barcode/QR or enter a voucher manually.
- List sorted by expiry, show at checkout at full brightness, record uses, usage history.
- Expiry reminders at 30, 7, 1 and 0 days.
