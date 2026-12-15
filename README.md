# فاتورتي — Fawateer

A small Arabic-first invoicing app for Android, for a salesman who works from his phone only.

He writes an invoice for a customer, picks USD or Lebanese lira for that invoice, adds his logo, then saves a
PDF into Downloads, shares it on WhatsApp or prints it. Everything stays on the phone: no account, no cloud,
no server.

## What it does

- Three documents: فاتورة, عرض سعر and إيصال استلام. Each has its own title on the PDF and its own number sequence.
- Customers: a saved list with the last invoice date on each row, a new customer added from the builder.
- Line items with quantity, unit price and an optional description. The description and the unit share the
  second line, «الوصف · الوحدة»; a long name wraps inside its column instead of being cut.
- المنتجات: a catalog of what he sells often, each product with name, price, unit, its own currency and an
  optional description. Picking a product into an invoice fills the line and carries the description with it.
- Drafts: an invoice in progress is kept on its own and takes a number only when it is saved as a finished
  document, so closing the app never loses what was typed.
- Per document: currency USD or LBP, discount, the amount paid and the balance due, and an optional note from
  a managed list.
- The sheet is a template he chooses (كلاسيكي, عصري, مختصر) with its own switches: title band and colour, logo,
  address, amount box, ruled table, paid rows, signature and terms, and the type it is set in: the family
  (Almarai, Cairo, Zain), the weight and the ink, from «تخصيص» in the preview.
- PDF at A4 or 80mm, chosen on the preview and remembered; save it into Downloads, share it, or print it.
- Saved documents list, grouped by month, with search, row actions, and editing the same document instead of
  saving a copy.
- Soft sounds on the taps that matter, with a switch in settings.
- Settings: business name, logo, phone, default currency, starting numbers, notes list.
- The app checks GitHub Releases on launch and offers a newer build.

## The web page

`docs/` is a static page served by GitHub Pages at <https://kira-l-codes.github.io/fawateer/>. It is the same
sheet, painted in the browser. One renderer, `pdf/SheetRenderer.kt`, computes the page as a neutral list of draw
operations; the phone preview, the PDF and `docs/sheet.js` all paint that list, so the three cannot drift apart.
`REVIEW.md` holds the rules that keep it that way.

## Status

Shipping. The latest signed release is v0.6.12:
<https://github.com/kira-l-codes/fawateer/releases/latest>. The signing key lives in Actions secrets only, and
the APK installs over the previous version with the data on the phone kept.

## Data on the phone

Every record is a JSON file in the app's own folder: `invoices.json`, `drafts.json`, `customers.json`,
`products.json`, `notes.json`, `settings.json`. Each file records the format that wrote it; a file written by a
newer version is refused whole rather than half read, writes are atomic, and the previous file is kept as `.bak`.

## Build

CI builds it. On a machine with the Android SDK:

```
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

- Kotlin + Jetpack Compose, minSdk 26, compileSdk 35.
- Package `lb.kiral.fatura`.
- `android.yml` runs the unit tests and the instrumented tests on an emulator, and writes screenshots and PDFs
  as evidence. `release-apk.yml` builds the signed APK for a `v*` tag and publishes it.

## Docs

- `CHANGELOG.md` — what changed in each version.
- `DECISIONS.md` — the choices behind the app, and why.
- `REVIEW.md` — where the app and the page live, and the rules for working here.
