# Changelog

## 0.8.5

- A splash screen: the app's name in navy as the hero, a hairline under it, and «made by kira» with
  kira in rust, on the paper background. It shows for a beat at launch and the invoices list follows.

## 0.8.4

- The app opens on the invoices list instead of a blank invoice. The list is what he comes back to
  read; a new invoice is the bar's middle button, one tap away.

## 0.8.3

- The three font chips in تخصيص are one row again: same width, same label size, same interface
  font, centred. Each name used to be drawn in its own face, so «Zain», «Cairo» and «Almarai» came
  out at three different sizes and weights and the row looked uneven. The face is still one tap
  away, on the page above the sheet.
- The web page's font buttons follow the same rule.

## 0.8.2

- The shop mark has a size and a place. «الحجم» in the تخصيص sheet is صغير / متوسط / كبير (26, 36 and
  46mm wide on A4) and «الموضع» is يمين / وسط / يسار, plus «بدون لوغو» to print the header without one.
  The mark keeps its own shape at every step.
- On the 80mm receipt the three places move the mark inside the column and the shop name stays centred
  under it; the sizes scale down to 20, 28 and 36mm, because a name beside the mark there wraps into
  three lines and breaks the header.

## 0.8.1

- The shop mark prints at its proper size. It was drawn into a fixed square that ignored the image's
  own shape, so a wide mark (a symbol with the shop's name beside it) printed as a small square. It is
  now fitted into the header box in its own shape: 36mm wide by 22mm tall on A4, 28mm by 12mm on 80mm,
  and a square mark is still as tall as the box.

## 0.8.0

- The invoice has type of its own: «تخصيص» beside the paper switch opens one sheet with three groups —
  الخط (Almarai, Cairo, Zain), الوزن (عادي, متوسط, عريض) and اللون (eight inks). The page above the sheet
  redraws on the same tap, and the choice is saved with the rest of the sheet's switches, so the preview,
  the printed PDF and the web page all print the same type.
- Every family ships three real weights, so a heavier sheet is a heavier drawing of the letters rather than
  an outline stretched by the paint, and the PDF embeds the font it was set in.
- Switching the sheet template keeps the type he chose.

## 0.7.2

- The pinch and the drag are smooth. The page used to be drawn again at twice the width in the middle
  of the gesture, which cost a frame and was felt as a stutter; it is drawn sharp once the fingers have
  been still for a moment instead, and nothing recomposes while the page is moving.

## 0.7.1

- The page in the preview moves under the finger: pinch to zoom up to five times, drag to pan, and a
  double tap goes back to the fit or in to where it was tapped. It works at A4 and at 80mm, and the page
  is drawn again at twice the width once it is zoomed, so the text stays sharp instead of stretched.
- The three chips at the top of the preview (فاتورة, عرض سعر, إيصال استلام) now switch the document being
  previewed, with that type's number, instead of only showing which one it was.

## 0.7.0

- Google Drive backup: link an account and the app keeps a daily copy of every data file in it, the last 7
  copies, with a notice after each copy and one when it fails, and a restore sheet that shows what is in
  the copy and takes a safety copy before touching anything.
- Restoring is all or nothing, and a damaged file is copied from its `.bak` rather than from its damaged text.

## 0.6.12

- A long item name wraps to a second line inside الصنف instead of being cut at the column edge, with an
  ellipsis if two lines are still not enough. الصنف takes 46mm and الوصف keeps 58mm; a row grows only when a
  second line exists, so an ordinary invoice is exactly as tall as before.

## 0.6.11

- A product carries an optional description. Picked into an invoice, the line reads «الوصف · الوحدة»:
  description first, the unit after it. With no description the unit stands alone; with neither, the line's
  description stays empty. The catalog row shows the description in muted text under the unit.

## 0.6.10

- An invoice in progress is kept as its own draft and takes a number only when it is saved as a finished
  document, so two drafts saved in a row are 0005 and 0006 and closing the app loses nothing.

## 0.6.9

- Sounds follow the app's own switch and the phone's silent or vibrate mode. The system touch-sound setting no
  longer vetoes them, and a row in settings plays the clips.
- Every data file records the format that wrote it, and a file from a newer version is refused instead of being
  half read.

## 0.6.8

- The app has an icon of its own: an adaptive bill mark, monochrome on themed icons.

## 0.6.7

- Saves are atomic: the file is written whole, the previous one is kept as `.bak`, and a save that fails says so
  instead of failing quietly.

## 0.6.6

- The first release that carries the product-sheet fixes and the sounds listed under 0.6.5.
- The signed build no longer runs out of memory while packaging the APK.
- A release tag is moved to the commit that was actually built, so an APK and its tag always match.

## 0.6.5

- The product sheet keeps its price and its buttons above the keyboard.
- Soft sounds on the taps that matter, with a switch in settings.
- No APK was published for this tag: the signed build failed. Both changes above reached the phone in 0.6.6.

## 0.6.4

- المنتجات: a catalog of what he sells often, each product with name, price, unit and its own currency. Pick a
  product into a line and the name, price and unit fill it.

## 0.6.3

- The raised centre action sits in the middle of the bottom bar at any width.
- The web page: the same sheet, painted in the browser. The phone preview, the PDF and the page now come from
  one list of draw operations.

## 0.6.2

- The first release after the sheet work that produced an APK. 0.6.0 and 0.6.1 failed in the signed build and
  published nothing.

## 0.6.0

- On A4 the totals sit at the left under the last column, the way the reference invoice prints them.
- The default terms line no longer repeats the cash-on-delivery footer.
- CI draws the sheet renders in the same run, so a change to the sheet can be judged from a file.

## 0.5.0

- The PDF is saved into the phone's Downloads, and a saved document is edited in place instead of saved as a copy.
- Row actions on the saved list, a title band on the sheet, and a save confirmation bar.
- A quote carries its own number label: رقم العرض.
- On both papers the details table sits under the shop block, so neither the shop name nor «المبلغ المستحق» is cut.
- The day is one tap on a calendar.

## 0.4.0

- Customers: the last invoice date on each row, a new customer in a bottom sheet, and deleting one is a long
  press with a question.
- The receipt closing line is drawn once, centred, and shrunk to fit the roll.
- The preview fits above the buttons with the footer line on screen and in the PDF, and no empty logo frame.
- The sheet is laid out from its top-left corner and scaled about it, so a long invoice stays whole.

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
