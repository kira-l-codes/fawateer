package lb.kiral.fatura

/** Where the invoice is printed: a normal A4 sheet, or an 80mm thermal receipt roll. */
enum class PaperSize(val label: String, val widthPt: Int) {
    A4("A4", 595),
    RECEIPT_80("80mm", 227)
}
