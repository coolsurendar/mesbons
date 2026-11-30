# Roadmap and ideas

Not started; listed so the context isn't lost.

## Sync between both phones

Firebase (free tier) with sign-in, Firestore for the rows and Storage for PDFs/photos. Needs conflict handling for
the remaining balance (two people can use the same voucher).

## Publishing on the Play Store

Similar apps exist (Google Wallet, Catima, Stocard, Up Cadeaux, gift-card balance apps), but none reads French
voucher PDFs, which is this app's main difference. Publishing would need:

- A real release signing key (the current APK uses the debug key).
- French UI (the app is in English today).
- An app lock or encryption, since codes and PINs are as good as cash.
- A privacy policy and the Play data-safety form.
- For a new personal developer account, a closed test with 12 testers for 14 days before production.

## Smaller ideas

- More brands in the brand colour/logo list and in the receipt store list.
- Home-screen widget showing the next voucher to expire.
