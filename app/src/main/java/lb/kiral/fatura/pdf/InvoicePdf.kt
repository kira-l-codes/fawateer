package lb.kiral.fatura.pdf

import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.formatDate
import lb.kiral.fatura.ltr
import lb.kiral.fatura.formatMoney
import java.io.File
import java.io.FileOutputStream

/**
 * Draws the invoice as a PDF at the paper size the person chose, so an 80mm print is a real
 * receipt layout and not a shrunken A4 sheet.
 */
object InvoicePdf {

    private const val NAVY = 0xFF14243B.toInt()
    private const val MUTED = 0xFF6B7280.toInt()
    private const val ORANGE = 0xFFC4551F.toInt()
    private const val LINE = 0xFFE2DCD2.toInt()
    private const val PAPER = 0xFFFBF9F6.toInt()

    /** The closing line the design ends every document with. */
    const val FOOTER = "شكراً لتعاملكم معنا — الدفع نقداً عند الاستلام"

    /**
     * The closing line is printed once. When the note already carries it, as the note picker offers,
     * the footer is dropped rather than printing the same sentence twice on the sheet.
     */
    fun needsFooter(note: String): Boolean = !note.replace("\u0640", "").contains("شكراً لتعاملكم معنا")

    fun write(invoice: Invoice, settings: Settings, file: File, paper: PaperSize) {
        file.parentFile?.mkdirs()
        val document = PdfDocument()
        when (paper) {
            PaperSize.A4 -> drawA4(document, invoice, settings)
            PaperSize.RECEIPT_80 -> drawReceipt(document, invoice, settings)
        }
        FileOutputStream(file).use { output -> document.writeTo(output) }
        document.close()
    }

    private fun paint(size: Float, color: Int = NAVY, bold: Boolean = false): Paint =
        Paint().apply {
            isAntiAlias = true
            textSize = size
            this.color = color
            typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            else Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

    private fun text(canvas: Canvas, value: String, x: Float, y: Float, paint: Paint, alignRight: Boolean) {
        paint.textAlign = if (alignRight) Paint.Align.RIGHT else Paint.Align.LEFT
        canvas.drawText(value, x, y, paint)
    }

    private fun wrap(value: String, paint: Paint, maxWidth: Float): List<String> {
        val words = value.split(' ').filter { it.isNotBlank() }
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) {
                current = candidate
            } else {
                lines.add(current)
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    private fun drawLogo(canvas: Canvas, settings: Settings, left: Float, top: Float, size: Float) {
        if (settings.logoPath.isBlank()) return
        val bitmap = runCatching { BitmapFactory.decodeFile(settings.logoPath) }.getOrNull() ?: return
        val target = RectF(left, top, left + size, top + size)
        canvas.drawBitmap(bitmap, null, target, Paint().apply { isAntiAlias = true })
    }

    private fun drawA4(document: PdfDocument, invoice: Invoice, settings: Settings) {
        val width = 595
        val height = 842
        val margin = 36f
        val right = width - margin
        val left = margin

        val page = document.startPage(PdfDocument.PageInfo.Builder(width, height, 1).create())
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        // The ink band prints the document's own word, exactly as the sheet on the phone does.
        val bandTop = margin - 14f
        canvas.drawRoundRect(RectF(left, bandTop, right, bandTop + 34f), 8f, 8f, Paint().apply { color = NAVY })
        val bandPaint = paint(16f, Color.WHITE, true)
        bandPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(invoice.type.title, left + (right - left) / 2f, bandTop + 23f, bandPaint)

        var y = bandTop + 52f
        val business = settings.businessName.ifBlank { invoice.type.title }
        text(canvas, business, right, y + 2f, paint(15f, NAVY, true), true)
        if (settings.phone.isNotBlank()) {
            // One line, always: the type shrinks until the number fits instead of splitting it.
            val phonePaint = paint(9.5f, MUTED)
            var phoneSize = 9.5f
            while (phonePaint.measureText(settings.phone) > 150f && phoneSize > 6f) {
                phoneSize -= 0.25f
                phonePaint.textSize = phoneSize
            }
            text(canvas, settings.phone, right, y + 17f, phonePaint, true)
        }
        drawLogo(canvas, settings, left, y - 10f, 46f)

        // Details table on the left, with the same total the sheet adds up below.
        val tableWidth = 196f
        val tableTop = y - 12f
        val rowHeight = 16f
        canvas.drawRoundRect(
            RectF(left, tableTop, left + tableWidth, tableTop + rowHeight * 3),
            6f, 6f,
            Paint().apply { style = Paint.Style.STROKE; strokeWidth = 0.8f; color = LINE }
        )
        val labelPaint = paint(8.5f, MUTED)
        val valuePaint = paint(9f, NAVY)
        val details = listOf(
            invoice.type.numberLabel to invoice.number.toString().padStart(4, '0'),
            "التاريخ" to formatDate(invoice.date),
            "المبلغ المستحق" to formatMoney(invoice.total, invoice.money)
        )
        details.forEachIndexed { index, detail ->
            val rowY = tableTop + rowHeight * index + 11f
            text(canvas, detail.first, left + tableWidth - 6f, rowY, labelPaint, true)
            text(canvas, detail.second, left + 6f, rowY, valuePaint, false)
            if (index < details.size - 1) {
                val lineY = tableTop + rowHeight * (index + 1)
                canvas.drawLine(left, lineY, left + tableWidth, lineY, paint(0.5f, LINE))
            }
        }

        y = tableTop + rowHeight * 3 + 16f
        val divider = paint(1f, LINE)
        canvas.drawLine(left, y, right, y, divider)
        y += 18f

        // Customer block
        canvas.drawRoundRect(RectF(left, y, right, y + 46f), 10f, 10f, Paint().apply { color = PAPER })
        text(canvas, "الزبون", right - 10f, y + 15f, paint(9f, MUTED), true)
        text(canvas, invoice.customer.name.ifBlank { "بلا زبون" }, right - 10f, y + 33f, paint(12f, NAVY, true), true)
        if (invoice.customer.phone.isNotBlank()) {
            text(canvas, invoice.customer.phone, left + 10f, y + 33f, paint(10f, MUTED), false)
        }
        y += 64f

        // Table header
        val header = paint(9.5f, MUTED, true)
        text(canvas, "الصنف", right, y, header, true)
        text(canvas, "الكمية", right - 210f, y, header, true)
        text(canvas, "السعر", right - 275f, y, header, true)
        text(canvas, "الإجمالي", right - 350f, y, header, true)
        y += 6f
        canvas.drawLine(left, y, right, y, divider)
        y += 18f

        val body = paint(10.5f, NAVY)
        val small = paint(10f, MUTED)
        invoice.items.forEach { item ->
            text(canvas, item.name, right, y, body, true)
            text(canvas, item.qty.toString(), right - 210f, y, body, true)
            text(canvas, formatMoney(item.unitPrice, invoice.money), right - 275f, y, small, true)
            text(canvas, formatMoney(item.total, invoice.money), right - 350f, y, body, true)
            y += 16f
            canvas.drawLine(left, y, right, y, paint(0.6f, LINE))
            y += 16f
        }

        y += 10f
        val totalsLabel = paint(11f, MUTED)
        val totalsValue = paint(11f, NAVY, true)
        text(canvas, "المجموع", right, y, totalsLabel, true)
        text(canvas, formatMoney(invoice.subtotal, invoice.money), right - 160f, y, totalsValue, true)
        y += 18f
        if (invoice.discount > 0.0) {
            text(canvas, "خصم", right, y, totalsLabel, true)
            text(canvas, "- " + formatMoney(invoice.discount, invoice.money), right - 160f, y, paint(11f, MUTED), true)
            y += 18f
        }
        canvas.drawLine(right - 200f, y, right, y, divider)
        y += 22f
        text(canvas, "الإجمالي", right, y, paint(13f, NAVY, true), true)
        text(canvas, formatMoney(invoice.total, invoice.money), right - 160f, y, paint(15f, ORANGE, true), true)

        // Note and footer
        if (invoice.note.isNotBlank()) {
            val notePaint = paint(9.5f, MUTED)
            var noteY = height - 90f
            wrap(invoice.note, notePaint, right - left).forEach { line ->
                text(canvas, line, right, noteY, notePaint, true)
                noteY += 13f
            }
        }
        if (needsFooter(invoice.note)) {
            text(canvas, FOOTER, width / 2f, height - 40f, paint(10f, MUTED), true)
        }

        document.finishPage(page)
    }

    private fun drawReceipt(document: PdfDocument, invoice: Invoice, settings: Settings) {
        val width = 227
        val margin = 12f
        val right = width - margin
        val left = margin
        val usable = right - left
        val height = (225 + invoice.items.size * 34 + if (invoice.note.isBlank()) 0 else 40).coerceAtLeast(320)

        val page = document.startPage(PdfDocument.PageInfo.Builder(width, height, 1).create())
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        var y = margin + 12f
        // The same band, at the width of the roll.
        canvas.drawRect(RectF(left, y - 10f, right, y + 6f), Paint().apply { color = NAVY })
        val bandPaint = paint(9f, Color.WHITE, true)
        bandPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(invoice.type.title, left + usable / 2f, y + 2f, bandPaint)
        y += 22f
        val business = settings.businessName.ifBlank { invoice.type.title }
        wrap(business, paint(12f, NAVY, true), usable).forEach { line ->
            text(canvas, line, right, y, paint(12f, NAVY, true), true)
            y += 15f
        }
        if (settings.phone.isNotBlank()) {
            val phonePaint = paint(9f, MUTED)
            var phoneSize = 9f
            while (phonePaint.measureText(settings.phone) > usable && phoneSize > 6f) {
                phoneSize -= 0.25f
                phonePaint.textSize = phoneSize
            }
            text(canvas, settings.phone, right, y, phonePaint, true)
            y += 12f
        }
        drawLogo(canvas, settings, left, y, 36f)
        y += 42f
        canvas.drawLine(left, y, right, y, paint(0.8f, LINE))
        y += 14f

        text(
            canvas,
            invoice.type.numberLabel + " " + ltr(invoice.number.toString().padStart(4, '0')),
            right, y, paint(9.5f, NAVY, true), true
        )
        y += 12f
        text(canvas, formatDate(invoice.date), right, y, paint(9f, MUTED), true)
        y += 12f
        text(canvas, "المبلغ المستحق " + formatMoney(invoice.total, invoice.money), right, y, paint(9f, MUTED), true)
        y += 13f
        text(canvas, invoice.customer.name.ifBlank { "بلا زبون" }, right, y, paint(10f, NAVY), true)
        y += 14f
        canvas.drawLine(left, y, right, y, paint(0.8f, LINE))
        y += 14f

        val itemPaint = paint(9.5f, NAVY)
        val small = paint(9f, MUTED)
        invoice.items.forEach { item ->
            wrap(item.name, itemPaint, usable).forEach { line ->
                text(canvas, line, right, y, itemPaint, true)
                y += 12f
            }
            text(canvas, "${item.qty} × ${formatMoney(item.unitPrice, invoice.money)}", left, y, small, false)
            text(canvas, formatMoney(item.total, invoice.money), right, y, itemPaint, true)
            y += 14f
        }

        canvas.drawLine(left, y, right, y, paint(0.8f, LINE))
        y += 14f
        text(canvas, "المجموع", right, y, paint(9.5f, MUTED), true)
        text(canvas, formatMoney(invoice.subtotal, invoice.money), left, y, paint(9.5f, NAVY), false)
        y += 13f
        if (invoice.discount > 0.0) {
            text(canvas, "خصم", right, y, paint(9.5f, MUTED), true)
            text(canvas, "- " + formatMoney(invoice.discount, invoice.money), left, y, paint(9.5f, MUTED), false)
            y += 13f
        }
        text(canvas, "الإجمالي", right, y, paint(11f, NAVY, true), true)
        text(canvas, formatMoney(invoice.total, invoice.money), left, y, paint(11f, ORANGE, true), false)
        y += 18f

        if (invoice.note.isNotBlank()) {
            val notePaint = paint(8.5f, MUTED)
            wrap(invoice.note, notePaint, usable).forEach { line ->
                text(canvas, line, right, y, notePaint, true)
                y += 11f
            }
        }
        // One centred line, shrunk until it fits the roll, and only when the note does not already
        // say the same thing.
        if (needsFooter(invoice.note)) {
            y += 12f
            var footerSize = 8f
            val footerPaint = paint(footerSize, MUTED)
            while (footerPaint.measureText(FOOTER) > usable && footerSize > 5f) {
                footerSize -= 0.25f
                footerPaint.textSize = footerSize
            }
            footerPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(FOOTER, left + usable / 2f, y, footerPaint)
        }

        document.finishPage(page)
    }
}
