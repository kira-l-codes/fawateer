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

## 2026-12-14 — One renderer, three viewers

The sheet is computed once, in `pdf/SheetRenderer.kt`, into a neutral list of draw operations
(`pdf/SheetOps.kt`): rectangles, lines, text and images in millimetres. That list is painted by the phone
preview, the PDF writer and the web page. Three layouts drawn separately drift apart the moment one of them is
touched, and the printed page is the one the customer keeps, so it cannot be the one that drifts.

## 2026-12-14 — A products catalog, and its description travels to the line

What the salesman sells often is its own file (`products.json`) beside invoices and customers. A product carries
a name, a price, a unit, its own currency and an optional description. Picking one into an invoice fills the
line. The line reads «الوصف · الوحدة»: the description first and the unit after it, because the unit is part of
what the customer reads and must not be pushed off the line by a description. An empty description is normal,
and an empty unit leaves the description alone.

## 2026-12-14 — An invoice in progress is a draft, not an invoice

The builder keeps what was typed as a draft, in `drafts.json`, so closing the app does not lose it. A draft
carries number 0 and takes its number only when it is saved as a finished document, so two drafts saved one
after the other are 0005 and 0006, and an abandoned draft never burns a number in the invoice sequence.

## 2026-12-14 — A data file says which format wrote it

Every JSON file records the format that wrote it. A file written by a newer version is refused whole rather
than half read, writes are atomic, and the previous file is kept as `.bak`. The records are the salesman's
invoices; refusing to open a file is recoverable, half-reading one is not.

## 2026-12-14 — The sounds follow his switch and the phone's silent mode

The app's own switch and the phone's silent, vibrate or do-not-disturb state are the only gates. The system
touch-sound setting is not a veto: a salesman with touch sounds off system-wide still wants to hear that a
document was saved.

## 2026-12-14 — Evidence comes from the emulator, on a throwaway branch

The `android` workflow runs the instrumented tests and writes screenshots and rendered PDFs. A commit whose
message carries `[evidence]` publishes them on the `evidence` branch, which is not a working branch and is never
merged. A visual claim is settled by looking at those files, not by reading the renderer.

## 2026-12-15 — A release tag names the commit that was built

The release workflow builds first and publishes only once the APK is attached, and the tag is moved to the
commit that produced the APK. A tag pointing at something other than the built commit is a release nobody can
reproduce.

## 2026-12-15 — الصنف is wider, and a long name wraps

The item name is what the customer reads on the page, so الصنف takes 46mm of the A4 table and a name that does
not fit wraps to a second line, with an ellipsis beyond that, instead of being cut silently. الوصف keeps enough
width for a sentence, and a row grows only when a second line exists, so an ordinary invoice keeps its height.

## 2026-12-16 — The type is a property of the sheet, and each weight is a real file

The family, the weight and the ink live on `SheetStyle` next to the switches, so the preview, the PDF and the
web page read one object and cannot drift. Each family ships three real files (400, 700, 900) instead of one
file stretched by the paint: a fake bold on Arabic distorts the joins, and the invoice is the thing the
customer keeps. A heading is one step above the sheet's own weight, and the heaviest step is where that stops,
so choosing عريض makes the whole page heavier without losing the hierarchy of size.
