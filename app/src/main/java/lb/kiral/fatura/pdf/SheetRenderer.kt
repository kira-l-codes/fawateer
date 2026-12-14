package lb.kiral.fatura.pdf

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.R
import lb.kiral.fatura.SheetStyle
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.formatDate
import lb.kiral.fatura.formatMoney
import lb.kiral.fatura.ltr

/**
 * Draws one sheet. The preview on the phone and the PDF that gets printed both come through here,
 * from the same [SheetStyle], so what he sees on screen is what comes out of the printer.
 *
 * Everything is laid out in millimetres and multiplied by [pxPerMm] as it is drawn, which is what
 * lets the same code paint a 400px preview and a 210mm page.
 */
class SheetRenderer(
    context: Context,
    private val invoice: Invoice,
    private val settings: Settings,
    private val paper: PaperSize
) {
    private val style: SheetStyle = settings.sheet
    private val cairo: Typeface =
        ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.DEFAULT
    private val mono: Typeface =
        ResourcesCompat.getFont(context, R.font.source_code_pro) ?: Typeface.MONOSPACE
    private val logo = runCatching {
        if (settings.logoPath.isBlank()) null else BitmapFactory.decodeFile(settings.logoPath)
    }.getOrNull()

    companion object {
        const val NAVY = 0xFF12263A.toInt()
        const val MUTED = 0xFF4D6076.toInt()
        const val ORANGE = 0xFFC05621.toInt()
        const val LINE = 0xFFE3E0D8.toInt()
        const val TINT = 0xFFF2F1ED.toInt()
        const val PAPER = 0xFFFFFFFF.toInt()

        fun widthMm(paper: PaperSize): Float = if (paper == PaperSize.A4) 210f else 80f
    }

    // ------------------------------------------------------------------ painting

    private var canvas: Canvas? = null
    private var scale = 1f

    private fun px(mm: Float): Float = mm * scale

    private fun paint(sizeMm: Float, color: Int, bold: Boolean = false, isMono: Boolean = false): Paint =
        Paint().apply {
            isAntiAlias = true
            textSize = px(sizeMm)
            this.color = color
            typeface = if (isMono) mono else cairo
            isFakeBoldText = bold && !isMono
        }

    private fun text(value: String, xMm: Float, yMm: Float, p: Paint, align: Align = Align.RIGHT) {
        val c = canvas ?: return
        p.textAlign = when (align) {
            Align.RIGHT -> Paint.Align.RIGHT
            Align.LEFT -> Paint.Align.LEFT
            Align.CENTER -> Paint.Align.CENTER
        }
        c.drawText(value, px(xMm), px(yMm), p)
    }

    private enum class Align { RIGHT, LEFT, CENTER }

    private fun fill(x: Float, y: Float, w: Float, h: Float, color: Int, radiusMm: Float = 0f) {
        val c = canvas ?: return
        val p = Paint().apply { isAntiAlias = true; this.color = color }
        if (radiusMm > 0f) c.drawRoundRect(RectF(px(x), px(y), px(x + w), px(y + h)), px(radiusMm), px(radiusMm), p)
        else c.drawRect(RectF(px(x), px(y), px(x + w), px(y + h)), p)
    }

    private fun stroke(x: Float, y: Float, w: Float, h: Float, color: Int, widthMm: Float = 0.25f, radiusMm: Float = 0f) {
        val c = canvas ?: return
        val p = Paint().apply {
            isAntiAlias = true; style = Paint.Style.STROKE; strokeWidth = px(widthMm); this.color = color
        }
        if (radiusMm > 0f) c.drawRoundRect(RectF(px(x), px(y), px(x + w), px(y + h)), px(radiusMm), px(radiusMm), p)
        else c.drawRect(RectF(px(x), px(y), px(x + w), px(y + h)), p)
    }

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int = LINE, widthMm: Float = 0.25f) {
        val c = canvas ?: return
        c.drawLine(px(x1), px(y1), px(x2), px(y2), Paint().apply {
            isAntiAlias = true; this.color = color; strokeWidth = px(widthMm)
        })
    }

    private fun wrap(value: String, p: Paint, maxMm: Float): List<String> {
        val words = value.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val max = px(maxMm)
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (p.measureText(candidate) <= max || current.isEmpty()) current = candidate
            else { lines.add(current); current = word }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    /** One line, trimmed with an ellipsis rather than spilling into the next column. */
    private fun fit(value: String, p: Paint, maxMm: Float): String {
        if (p.measureText(value) <= px(maxMm)) return value
        var cut = value
        while (cut.isNotEmpty() && p.measureText("$cut…") > px(maxMm)) cut = cut.dropLast(1)
        return "$cut…"
    }

    private fun money(value: Double) = formatMoney(value, invoice.money)
    private fun moneyLtr(value: Double) = ltr(formatMoney(value, invoice.money))

    // -------------------------------------------------------------------- layout

    /** Lays the sheet out; with a canvas it also draws it. Returns the height it needs, in mm. */
    fun render(target: Canvas?, pxPerMm: Float): Float {
        canvas = target
        scale = pxPerMm
        return if (paper == PaperSize.A4) a4() else receipt()
    }

    private fun a4(): Float {
        val margin = 10f
        val left = margin
        val right = 210f - margin
        val contentW = right - left
        var y = margin

        if (style.band) {
            fill(left, y, contentW, 10f, style.bandColor.toInt(), 1.5f)
            text(invoice.type.title, left + contentW / 2f, y + 6.9f, paint(5.2f, Color.WHITE, true), Align.CENTER)
            y += 16f
        }

        // Shop mark on the right, the address block centred beside it.
        val headTop = y
        var addressBottom = headTop
        if (style.logo) {
            if (logo != null) {
                canvas?.let { c ->
                    c.drawBitmap(logo, null, RectF(px(right - 20f), px(headTop), px(right), px(headTop + 20f)), Paint().apply { isAntiAlias = true })
                }
            } else {
                val p = Paint().apply {
                    isAntiAlias = true; style = Paint.Style.STROKE; strokeWidth = px(0.3f); color = MUTED
                    pathEffect = DashPathEffect(floatArrayOf(px(1.2f), px(1.2f)), 0f)
                }
                canvas?.drawRoundRect(RectF(px(right - 20f), px(headTop), px(right), px(headTop + 20f)), px(1.5f), px(1.5f), p)
                text("الشعار", right - 10f, headTop + 11f, paint(3f, MUTED), Align.CENTER)
            }
        }
        val namePaint = paint(5.4f, NAVY, true)
        val linePaint = paint(3.2f, MUTED)
        val business = settings.businessName.ifBlank { invoice.type.title }
        var ty = headTop + 5.6f
        wrap(business, namePaint, if (style.logo) contentW - 26f else contentW).forEach {
            text(it, left + (contentW - if (style.logo) 26f else 0f) / 2f, ty, namePaint, Align.CENTER)
            ty += 6.2f
        }
        if (style.address) {
            val centre = left + (contentW - if (style.logo) 26f else 0f) / 2f
            val linePaint2 = paint(3.2f, MUTED)
            settings.address.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.forEach { addressLine ->
                text(addressLine, centre, ty, linePaint2, Align.CENTER)
                ty += 4.4f
            }
            if (settings.phone.isNotBlank()) {
                val p = paint(3.2f, MUTED, false, true)
                var size = 3.2f
                while (p.measureText(settings.phone) > px(60f) && size > 2.2f) { size -= 0.1f; p.textSize = px(size) }
                text(settings.phone, centre, ty, p, Align.CENTER)
                ty += 4.4f
            }
        }
        addressBottom = maxOf(headTop + if (style.logo) 20f else 0f, ty)
        y = addressBottom + 6f

        // The amount-due box, and the customer beside it.
        val boxW = 78f
        val boxH = 21f
        val boxTop = y
        if (style.amountBox) {
            stroke(right - boxW, boxTop, boxW, boxH, NAVY, 0.3f, 1f)
            val rows = listOf(
                invoice.type.numberLabel to ltr(invoice.number.toString().padStart(4, '0')),
                "التاريخ" to formatDate(invoice.date),
                "المبلغ المستحق" to moneyLtr(invoice.total)
            )
            rows.forEachIndexed { index, (label, value) ->
                val rowTop = boxTop + index * 7f
                fill(right - 30f, rowTop, 30f, 7f, TINT)
                if (index > 0) line(right - boxW, rowTop, right, rowTop, LINE)
                line(right - 30f, rowTop, right - 30f, rowTop + 7f, LINE)
                text(label, right - 2f, rowTop + 4.7f, paint(3.1f, NAVY, true), Align.RIGHT)
                text(value, right - 32f, rowTop + 4.7f, paint(3.4f, NAVY, false, true), Align.RIGHT)
            }
        }
        var billBottom = boxTop
        if (invoice.customer.name.isNotBlank() || invoice.customer.phone.isNotBlank()) {
            var by = boxTop + 3.2f
            text("إلى", left + 60f, by, paint(3f, MUTED), Align.RIGHT)
            by += 5.2f
            text(invoice.customer.name.ifBlank { "بلا زبون" }, left + 60f, by, paint(4.4f, NAVY, true), Align.RIGHT)
            by += 4.8f
            if (invoice.customer.phone.isNotBlank()) {
                text(ltr(invoice.customer.phone), left + 60f, by, paint(3.2f, MUTED, false, true), Align.RIGHT)
                by += 4.4f
            }
            billBottom = by
        }
        y = maxOf(boxTop + if (style.amountBox) boxH else 0f, billBottom) + 8f

        // Items.
        val cols = floatArrayOf(36f, 68f, 28f, 16f, 42f)
        val headerH = 7.5f
        val rowH = 8.5f
        if (style.ruled) {
            fill(left, y, contentW, headerH, TINT)
            stroke(left, y, contentW, headerH, LINE)
        }
        val headerPaint = paint(3.2f, NAVY, true)
        val colX = floatArrayOf(right, right - cols[0], right - cols[0] - cols[1], right - cols[0] - cols[1] - cols[2], right - cols[0] - cols[1] - cols[2] - cols[3])
        text("الصنف", colX[0] - 2f, y + 5f, headerPaint, Align.RIGHT)
        text("الوصف", colX[1] - 2f, y + 5f, headerPaint, Align.RIGHT)
        text("سعر الوحدة", colX[2] - cols[2] / 2f, y + 5f, headerPaint, Align.CENTER)
        text("الكمية", colX[3] - cols[3] / 2f, y + 5f, headerPaint, Align.CENTER)
        text("السعر", colX[4] - cols[4] / 2f, y + 5f, headerPaint, Align.CENTER)
        if (style.ruled) {
            for (i in 1 until cols.size) {
                val x = colX[i]
                line(x, y, x, y + headerH, LINE)
            }
        } else {
            line(left, y + headerH, right, y + headerH, LINE, 0.4f)
        }
        y += headerH

        val itemPaint = paint(3.4f, NAVY)
        val descPaint = paint(3f, MUTED)
        val numPaint = paint(3.3f, NAVY, false, true)
        invoice.items.forEach { item ->
            text(fit(item.name, itemPaint, cols[0] - 4f), colX[0] - 2f, y + 5.5f, itemPaint, Align.RIGHT)
            text(fit(item.desc, descPaint, cols[1] - 4f), colX[1] - 2f, y + 5.5f, descPaint, Align.RIGHT)
            text(ltr(formatMoney(item.unitPrice, invoice.money)), colX[2] - cols[2] / 2f, y + 5.5f, numPaint, Align.CENTER)
            text(item.qty.toString(), colX[3] - cols[3] / 2f, y + 5.5f, numPaint, Align.CENTER)
            text(ltr(formatMoney(item.total, invoice.money)), colX[4] - cols[4] / 2f, y + 5.5f, numPaint, Align.CENTER)
            if (style.ruled) stroke(left, y, contentW, rowH, LINE) else line(left, y + rowH, right, y + rowH, LINE)
            if (style.ruled) {
                for (i in 1 until cols.size) line(colX[i], y, colX[i], y + rowH, LINE)
            }
            y += rowH
        }

        // Totals.
        y += 5f
        val rows = mutableListOf<Triple<String, String, Boolean>>()
        rows.add(Triple("المجموع الجزئي", moneyLtr(invoice.subtotal), false))
        if (invoice.discount > 0.0) rows.add(Triple("خصم", ltr("- " + formatMoney(invoice.discount, invoice.money)), false))
        rows.add(Triple("المجموع", moneyLtr(invoice.total), false))
        if (style.paidRows) {
            rows.add(Triple("المبلغ المدفوع", moneyLtr(invoice.paid), false))
            rows.add(Triple("الرصيد المستحق", moneyLtr(invoice.balance), true))
        }
        // The totals sit at the left of an A4 page, under the last column, the way the reference
        // prints them: the eye finishes the sheet there.
        val totalsW = 88f
        val totalRowH = 7f
        val totalsTop = y
        val totalsLeft = left
        val totalsRight = left + totalsW
        if (style.ruled) {
            stroke(totalsLeft, totalsTop, totalsW, totalRowH * rows.size, NAVY, 0.3f, 1f)
        }
        rows.forEachIndexed { index, (label, value, last) ->
            val rowTop = totalsTop + index * totalRowH
            val highlight = last && style.paidRows
            if (highlight) fill(totalsLeft, rowTop, totalsW, totalRowH, style.bandColor.toInt())
            if (style.ruled) {
                fill(totalsRight - 34f, rowTop, 34f, totalRowH, if (highlight) style.bandColor.toInt() else TINT)
                if (index > 0) line(totalsLeft, rowTop, totalsRight, rowTop, LINE)
                line(totalsRight - 34f, rowTop, totalsRight - 34f, rowTop + totalRowH, LINE)
            } else if (index > 0) {
                line(totalsLeft, rowTop, totalsRight, rowTop, LINE)
            }
            val color = if (highlight) Color.WHITE else NAVY
            text(label, totalsRight - 2f, rowTop + 4.8f, paint(3.2f, color, true), Align.RIGHT)
            text(value, totalsLeft + 2f, rowTop + 4.8f, paint(3.5f, color, last, true), Align.LEFT)
        }
        y = totalsTop + totalRowH * rows.size + 6f

        // Note, signature, terms.
        if (invoice.note.isNotBlank()) {
            val notePaint = paint(3f, MUTED)
            wrap(invoice.note, notePaint, contentW).forEach {
                text(it, right, y + 3.6f, notePaint, Align.RIGHT)
                y += 4.2f
            }
            y += 4f
        }
        if (style.signature) {
            y = maxOf(y + 14f, 246f)
            line(left + 15f, y, left + 95f, y, MUTED, 0.3f)
            text("التوقيع", left + 55f, y - 2f, paint(3.2f, NAVY, true), Align.CENTER)
            y += 8f
        }
        if (style.terms && settings.termsText.isNotBlank()) {
            y += 4f
            text("شروط الفاتورة", 105f, y, paint(3.2f, NAVY, true), Align.CENTER)
            y += 4.6f
            val termsPaint = paint(3f, MUTED)
            wrap(settings.termsText, termsPaint, 150f).forEach {
                text(it, 105f, y, termsPaint, Align.CENTER)
                y += 4.2f
            }
        }
        if (InvoicePdf.needsFooter(invoice.note)) {
            y += 4f
            val p = paint(3f, MUTED)
            var size = 3f
            while (p.measureText(InvoicePdf.FOOTER) > px(150f) && size > 2.2f) { size -= 0.1f; p.textSize = px(size) }
            text(InvoicePdf.FOOTER, 105f, y, p, Align.CENTER)
            y += 4f
        }
        return maxOf(297f, y + 6f)
    }

    private fun receipt(): Float {
        val margin = 4f
        val left = margin
        val right = 80f - margin
        val contentW = right - left
        var y = 5f

        if (style.band) {
            fill(left, y, contentW, 8f, style.bandColor.toInt(), 1f)
            text(invoice.type.title, left + contentW / 2f, y + 5.5f, paint(3.9f, Color.WHITE, true), Align.CENTER)
            y += 12f
        }

        if (style.logo) {
            val size = 11f
            val x = left + contentW / 2f - size / 2f
            if (logo != null) {
                canvas?.drawBitmap(logo, null, RectF(px(x), px(y), px(x + size), px(y + size)), Paint().apply { isAntiAlias = true })
            } else {
                val p = Paint().apply {
                    isAntiAlias = true; style = Paint.Style.STROKE; strokeWidth = px(0.25f); color = MUTED
                    pathEffect = DashPathEffect(floatArrayOf(px(1f), px(1f)), 0f)
                }
                canvas?.drawRoundRect(RectF(px(x), px(y), px(x + size), px(y + size)), px(1f), px(1f), p)
                text("الشعار", left + contentW / 2f, y + 6.2f, paint(2.2f, MUTED), Align.CENTER)
            }
            y += size + 3f
        }

        val namePaint = paint(3.9f, NAVY, true)
        wrap(settings.businessName.ifBlank { invoice.type.title }, namePaint, contentW).forEach {
            text(it, left + contentW / 2f, y + 3f, namePaint, Align.CENTER)
            y += 4.6f
        }
        if (style.address) {
            val centre = left + contentW / 2f
            val addrPaint = paint(2.6f, MUTED)
            settings.address.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.forEach { addressLine ->
                text(addressLine, centre, y + 2.6f, addrPaint, Align.CENTER)
                y += 3.6f
            }
            if (settings.phone.isNotBlank()) {
                val p = paint(2.7f, MUTED, false, true)
                var size = 2.7f
                while (p.measureText(settings.phone) > px(contentW) && size > 1.8f) { size -= 0.1f; p.textSize = px(size) }
                text(settings.phone, centre, y + 2.6f, p, Align.CENTER)
                y += 3.8f
            }
        }
        y += 2f

        if (style.amountBox) {
            val rows = listOf(
                invoice.type.numberLabel to ltr(invoice.number.toString().padStart(4, '0')),
                "التاريخ" to formatDate(invoice.date),
                "المبلغ المستحق" to moneyLtr(invoice.total)
            )
            val h = 5.6f
            stroke(left, y, contentW, h * 3, NAVY, 0.25f, 0.8f)
            rows.forEachIndexed { index, (label, value) ->
                val rowTop = y + index * h
                fill(right - 26f, rowTop, 26f, h, TINT)
                if (index > 0) line(left, rowTop, right, rowTop, LINE)
                line(right - 26f, rowTop, right - 26f, rowTop + h, LINE)
                text(label, right - 1.5f, rowTop + 3.7f, paint(2.5f, NAVY, true), Align.RIGHT)
                text(value, right - 27.5f, rowTop + 3.7f, paint(2.7f, NAVY, false, true), Align.RIGHT)
            }
            y += h * 3 + 3f
        }

        if (invoice.customer.name.isNotBlank() || invoice.customer.phone.isNotBlank()) {
            text("إلى", right, y + 2.6f, paint(2.4f, MUTED), Align.RIGHT)
            y += 4f
            text(invoice.customer.name.ifBlank { "بلا زبون" }, right, y + 2.8f, paint(3.2f, NAVY, true), Align.RIGHT)
            y += 4.4f
            if (invoice.customer.phone.isNotBlank()) {
                text(ltr(invoice.customer.phone), right, y + 2.6f, paint(2.6f, MUTED, false, true), Align.RIGHT)
                y += 3.8f
            }
        }
        line(left, y + 1f, right, y + 1f, LINE, 0.3f)
        y += 4f

        val itemPaint = paint(3f, NAVY, true)
        val descPaint = paint(2.6f, MUTED)
        val numPaint = paint(2.6f, MUTED, false, true)
        val totalPaint = paint(3f, NAVY, true, true)
        invoice.items.forEach { item ->
            wrap(item.name, itemPaint, contentW).forEach {
                text(it, right, y + 2.9f, itemPaint, Align.RIGHT)
                y += 4f
            }
            if (item.desc.isNotBlank()) {
                wrap(item.desc, descPaint, contentW).forEach {
                    text(it, right, y + 2.6f, descPaint, Align.RIGHT)
                    y += 3.6f
                }
            }
            text(item.qty.toString() + " × " + formatMoney(item.unitPrice, invoice.money), right, y + 2.7f, numPaint, Align.RIGHT)
            text(formatMoney(item.total, invoice.money), left, y + 2.9f, totalPaint, Align.LEFT)
            y += 4f
            line(left, y, right, y, LINE, 0.25f)
            y += 2.4f
        }

        val rows = mutableListOf<Triple<String, String, Boolean>>()
        rows.add(Triple("المجموع الجزئي", moneyLtr(invoice.subtotal), false))
        if (invoice.discount > 0.0) rows.add(Triple("خصم", ltr("- " + formatMoney(invoice.discount, invoice.money)), false))
        rows.add(Triple("المجموع", moneyLtr(invoice.total), false))
        if (style.paidRows) {
            rows.add(Triple("المبلغ المدفوع", moneyLtr(invoice.paid), false))
            rows.add(Triple("الرصيد المستحق", moneyLtr(invoice.balance), true))
        }
        val rowH = 5.2f
        val totalsTop = y
        if (style.ruled) stroke(left, totalsTop, contentW, rowH * rows.size, NAVY, 0.25f, 0.8f)
        rows.forEachIndexed { index, (label, value, last) ->
            val rowTop = totalsTop + index * rowH
            val highlight = last && style.paidRows
            if (highlight) fill(left, rowTop, contentW, rowH, style.bandColor.toInt())
            if (style.ruled && !highlight) fill(right - 26f, rowTop, 26f, rowH, TINT)
            if (index > 0) line(left, rowTop, right, rowTop, LINE)
            if (style.ruled) line(right - 26f, rowTop, right - 26f, rowTop + rowH, LINE)
            val color = if (highlight) Color.WHITE else NAVY
            text(label, right - 1.5f, rowTop + 3.5f, paint(2.6f, color, true), Align.RIGHT)
            text(value, left + 1.5f, rowTop + 3.5f, paint(2.8f, color, last, true), Align.LEFT)
        }
        y = totalsTop + rowH * rows.size + 3f

        if (invoice.note.isNotBlank()) {
            val notePaint = paint(2.5f, MUTED)
            wrap(invoice.note, notePaint, contentW).forEach {
                text(it, left + contentW / 2f, y + 2.6f, notePaint, Align.CENTER)
                y += 3.6f
            }
            y += 1.5f
        }
        if (style.signature) {
            y += 6f
            line(left + 8f, y, right - 8f, y, MUTED, 0.25f)
            text("التوقيع", left + contentW / 2f, y - 1.6f, paint(2.5f, NAVY, true), Align.CENTER)
            y += 4.5f
        }
        if (style.terms && settings.termsText.isNotBlank()) {
            y += 2f
            val termsPaint = paint(2.4f, MUTED)
            wrap(settings.termsText, termsPaint, contentW).forEach {
                text(it, left + contentW / 2f, y + 2.5f, termsPaint, Align.CENTER)
                y += 3.4f
            }
        }
        if (InvoicePdf.needsFooter(invoice.note)) {
            y += 2.5f
            val p = paint(2.4f, MUTED)
            var size = 2.4f
            while (p.measureText(InvoicePdf.FOOTER) > px(contentW) && size > 1.6f) { size -= 0.1f; p.textSize = px(size) }
            text(InvoicePdf.FOOTER, left + contentW / 2f, y, p, Align.CENTER)
            y += 3f
        }
        return y + 4f
    }
}
