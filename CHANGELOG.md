# Changelog

## 0.1.0

- Project set up: Kotlin + Jetpack Compose, package `lb.kiral.fatura`, app name «فاتورتي».
- Invoice model: three document types (فاتورة, عرض سعر, إيصال استلام), per-type numbering, USD or LBP per invoice,
  line items, discount, note, numeric DD/MM/YYYY dates.
- Invoice builder screen: type switch, currency switch, invoice number, customer row, date, item cards with
  quantity stepper and editable unit price, totals, preview button.
- Unit tests for the invoice totals, the document label, money and date formatting.
- CI: unit tests and a debug APK on every push.
