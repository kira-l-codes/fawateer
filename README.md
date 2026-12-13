# فاتورتي — Fawateer

A small Arabic-first invoicing app for Android, for a salesman who works from his phone only.

He writes an invoice for a customer, picks USD or Lebanese lira for that invoice, adds his logo,
then exports a PDF to share on WhatsApp or prints it. Everything stays on the phone: no account,
no cloud, no server.

## What it does

- Three documents: فاتورة, عرض سعر and إيصال استلام. Each has its own title on the PDF and its own number sequence.
- Per invoice: customer (picked from a saved list or added on the spot), line items with quantity and unit price, discount, an optional note from a managed list of notes.
- Currency per invoice: USD or LBP.
- PDF preview at A4 or 80mm, chosen on the preview screen and remembered; share the PDF, or print it.
- Saved invoices list, grouped by month, with search.
- Settings: business name, logo, phone, default currency, starting numbers, notes list.

## Status

Early. The project is set up and the invoice builder screen is in place; the rest of the flow is being built.

## Build

CI builds it. On a machine with the Android SDK:

```
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

- Kotlin + Jetpack Compose, minSdk 26, compileSdk 35.
- Package `lb.kiral.fatura`.

## Docs

- `CHANGELOG.md` — what changed in each version.
- `DECISIONS.md` — the choices behind the app, and why.
