# Decisions

## 2026-12-13 — Three document types, not one

The app produces فاتورة, عرض سعر and إيصال استلام. A salesman quotes before he invoices and receipts after he
gets paid, and all three carry the same items and totals, so they share one builder and one PDF layout instead of
three screens. Each type keeps its own number sequence, so an invoice number never collides with a quote number.

## 2026-12-13 — Currency is chosen per invoice

The same customer may be quoted in dollars one week and in lira the next, so the currency is a control on the
invoice, not a setting. Amounts are stored with the currency they were written in; no conversion happens anywhere.

## 2026-12-13 — Paper size is chosen on the preview, not buried in settings

The person printing decides: an A4 sheet on a normal printer, or an 80mm roll on a thermal receipt printer. The
switch sits next to the print button, the choice is remembered for next time, and the PDF is laid out at the chosen
size so an 80mm print is not a shrunken A4.

## 2026-12-13 — Everything stays on the phone

No account, no cloud, no server. Invoices, customers and notes are files on the device. That keeps the app usable
with no sign-up and keeps the customer list private to the phone.

## 2026-12-13 — Public repository, so updates work from inside the app

The app checks GitHub Releases for a newer version and shows an update card when there is one, the way the other
apps in this account do. That needs the release to be publicly downloadable, so the repository is public. No customer
data, keystore or token is ever committed: the signing key lives in Actions secrets only.
