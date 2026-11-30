# Decisions and lessons learned

Short records of the choices made while building the app, and why. Newest last.

## Native Kotlin + Compose, Android only

Both users have Samsung phones (S20, S23). Native gives the best access to ML Kit, WorkManager and the share sheet,
and no cross-platform layer is needed.

## Local-first, sideloaded

The app is installed by sending the APK (e.g. over WhatsApp) and allowing *Install unknown apps*. All data stays on
the phone. Sync between the two phones via Firebase (free tier accepted) is planned but not built; until then the
zip backup moves data between phones.

## No automatic balance check

Considered: calling brand APIs or scraping balance pages. Rejected: there are no public APIs, the Leroy Merlin page
returns 403 to non-browser clients, and the Fnac/Darty balance is only available by phone. Chosen: a one-tap
"Check balance" that copies the code, opens the page or dials the hotline, then asks for the balance on return,
plus a "how much did you spend?" prompt after checkout. A button to open the BoursoBank app was considered and
dropped as not needed.

## Parse PDF text, not a fixed template

Vouchers from different brands (Leroy Merlin, Pathé, Fnac Darty) share BoursoBank's wording but not its layout, so
`VoucherTextParser` uses labelled regexes over the extracted text. Lessons:

- Titles can contain `|`, `&`, `/`, `+` ("FNAC | DARTY"); the brand is cleaned to "Fnac Darty".
- Amounts: a comma means dots are thousand separators (`1.250,00`); otherwise a dot is the decimal point (`12.50`).
- When there is no balance link, the hotline number in the text becomes a `tel:` URL.

## Logos cropped from the rendered page

The embedded logos are JPEG 2000 with soft masks, which Android's decoders do not support. Instead of adding a
JPEG 2000 library, the app finds where the image is drawn and crops that area from the rendered page. Busy card
artwork looked wrong on a white tile, so the edge-plainness check chooses the tile colour.

## Release build size

The debug APK with all libraries was about 98 MB. R8 minify/shrink and limiting to `arm64-v8a` brought it to
about 18 MB; adding on-device text recognition for receipts raised it to about 31 MB. Accepted, since OCR works
offline and nothing is sent to a server.

## Receipts: on-device OCR, user confirms

Receipt fields are only prefilled; the user always reviews them. Defaults: warranty 2 years (French legal
conformity guarantee), presets 0/1/2/3/5 years; return window presets none/14/30 days. Receipts are archived rather
than deleted by default because they may be needed after the warranty ends.

## Reminders run on every start too

A forced periodic WorkManager run did not fire reliably during testing, and Samsung may defer periodic work. A
one-time run at every app start catches up; per-row "last threshold notified" fields prevent duplicates.

## Background deletes use an app-wide scope

Deleting from a screen's coroutine scope could be cancelled when the screen closes and leave files behind. Deletes
run in `AppContainer.appScope`.

## Data safety

Real voucher PDFs contain codes and PINs that work like cash. They are never committed and never used in unit
tests (tests use fake codes). Emulator data is wiped after testing with real PDFs. `dist/` (APKs, screenshots) is
git-ignored.
