# Changelog

## 0.3.0

- A bottom navigation bar: الفواتير, زبائن, الإعدادات, and a raised centre action that starts a new invoice.
  The builder and the preview keep it out.
- The app updates itself: the card downloads the release APK, hands it to the system installer, explains
  the install permission when it is off, and remembers a version that was skipped.
- A customer name in the invoices list wraps instead of being clipped at a large system font.

## 0.2.4

- The look is rebuilt against the approved Stitch screens: Cairo and Source Code Pro, the sampled palette,
  the design's type scale, radii and borders, and every screen laid out to match.
- The invoices list keeps the design's one-line row, with the PDF mark dropping to its icon on a narrow screen.

## 0.2.3

- The invoices list title keeps its natural width, so it no longer clips on a 320dp screen.

## 0.2.2

- The 80mm preview stacks each item on two lines, like the printed receipt, instead of squeezing four
  columns into a receipt width and breaking the item name.

## 0.2.1

- Every screen now starts below the status bar and stops above the navigation bar, so no title or button sits
  under the clock, on any phone.
- The invoices screen has a proper bar: back arrow, the title, and settings as an icon.
- The invoice number can no longer be typed by accident: it comes from the running number in settings and
  increments by one for each saved document.
- Saving a document with no items asks first instead of quietly saving a 0.00 invoice.
- The preview no longer shows an empty logo frame when no logo is set.

## 0.2.0

- The builder now follows the approved design: back arrow and title with the currency switch on one line,
  the three document types as one compact row, the customer row with an avatar and a bordered picker button,
  one card per item with a trash icon, a name field, the line total, a minus / quantity / plus stepper and a
  unit price field that shows the currency, an «إضافة صنف» button, and a compact totals bar that leaves the
  last card clear of it.
- The app reads right to left on any phone, whatever the phone's language is.
- Amounts and phone numbers keep their own direction inside the Arabic text, in the screens and in the PDFs.
- The logo is drawn in the preview and on both PDFs, and no longer covers the document title.
- Each PDF is named after its paper size, so the A4 and 80mm files no longer overwrite each other.
- The 80mm print job goes out with an 80mm-wide paper size instead of A4.
- The app checks the published releases on launch and offers a newer build.

## 0.1.0

- Project set up: Kotlin + Jetpack Compose, package `lb.kiral.fatura`, app name «فاتورتي».
- Invoice model: three document types (فاتورة, عرض سعر, إيصال استلام), per-type numbering, USD or LBP per invoice,
  line items, discount, note, numeric DD/MM/YYYY dates.
- Invoice builder screen: type switch, currency switch, invoice number, customer row, date, item cards with
  quantity stepper and editable unit price, totals, preview button.
- Unit tests for the invoice totals, the document label, money and date formatting.
- CI: unit tests and a debug APK on every push.
