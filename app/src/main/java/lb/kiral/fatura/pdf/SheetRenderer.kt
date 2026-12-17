package lb.kiral.fatura.pdf

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.LogoPlace
import lb.kiral.fatura.SheetStyle
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.formatDate
import lb.kiral.fatura.formatMoney
import lb.kiral.fatura.ltr
import kotlin.math.min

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
    private val faces: List<Typeface> = SheetFonts.faces(context, style.font)
    private val mono: Typeface = SheetFonts.mono(context)
    /** The ink the sheet's words are printed in. */
    private val ink: Int = style.ink.toInt()
    private val logo = runCatching {
        if (settings.logoPath.isBlank()) null else BitmapFactory.decodeFile(settings.logoPath)
    }.getOrNull()

    companion object {
        /** Measurement scale in pixels per millimetre; the ops never depend on it. */
        const val MEASURE_SCALE = 8f

        /** The ink every sheet started with, before he could choose another. */
        const val NAVY = 0xFF12263A.toInt()
        const val MUTED = 0xFF4D6076.toInt()
        const val ORANGE = 0xFFC05621.toInt()
        const val LINE = 0xFFE3E0D8.toInt()
        const val TINT = 0xFFF2F1ED.toInt()
        const val PAPER = 0xFFFFFFFF.toInt()

        fun widthMm(paper: PaperSize): Float = if (paper == PaperSize.A4) 210f else 80f
    }

    // ------------------------------------------------------------------ painting

    private val ops = mutableListOf<SheetOp>()

    /**
     * Measurement runs at a fixed scale, never at the output scale, so the list of operations is
     * the same for a small preview, a printed page and the web page. Line breaks cannot depend on
     * how big the sheet is being drawn.
     */
    private val scale = MEASURE_SCALE

    private fun px(mm: Float): Float = mm * scale

    /**
     * The largest copy of an image of [widthPx] by [heightPx] that fits a [boxW] by [boxH] box,
     * centred in it, as {left, top, width, height} in millimetres.
     *
     * The mark is fitted, never stretched: a wide shop mark squeezed into a square prints as a mark
     * too small to read, and the shape of a logo is part of the logo.
     */
    private fun fitted(widthPx: Int, heightPx: Int, boxW: Float, boxH: Float): FloatArray {
        if (widthPx <= 0 || heightPx <= 0) return floatArrayOf(0f, 0f, boxW, boxH)
        val fit = min(boxW / widthPx, boxH / heightPx)
        val w = widthPx * fit
        val h = heightPx * fit
        return floatArrayOf((boxW - w) / 2f, (boxH - h) / 2f, w, h)
    }

    private fun paint(sizeMm: Float, color: Int, bold: Boolean = false, isMono: Boolean = false): Paint {
        // The face is chosen out here: inside Paint's own scope `style` is the paint's fill style.
        val face = if (isMono) mono else faces[SheetFonts.step(style.weight, bold)]
        return Paint().apply {
            isAntiAlias = true
            textSize = px(sizeMm)
            this.color = color
            typeface = face
        }
    }

    private fun text(value: String, xMm: Float, yMm: Float, p: Paint, align: Align = Align.RIGHT) {
        ops.add(
            SheetOp.Text(
                text = value,
                x = xMm,
                y = yMm,
                sizeMm = p.textSize / scale,
                color = p.color,
                bold = p.typeface !== mono && p.typeface !== faces[SheetFonts.step(style.weight, false)],
                mono = p.typeface === mono,
                align = align.name.lowercase()
            )
        )
    }

    private enum class Align { RIGHT, LEFT, CENTER }

    private fun fill(x: Float, y: Float, w: Float, h: Float, color: Int, radiusMm: Float = 0f) {
        ops.add(SheetOp.Rect(x, y, w, h, color, radiusMm))
    }

    private fun stroke(x: Float, y: Float, w: Float, h: Float, color: Int, widthMm: Float = 0.25f, radiusMm: Float = 0f) {
        ops.add(SheetOp.Rect(x, y, w, h, color, radiusMm, stroke = true, strokeWidth = widthMm))
    }

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int = LINE, widthMm: Float = 0.25f) {
        ops.add(SheetOp.Line(x1, y1, x2, y2, color, widthMm))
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
    /**
     * The words of a cell, wrapped to the width it has, and capped: the last line it keeps is cut
     * with an ellipsis rather than running into the next column. A blank value gives no lines at
     * all, so an empty description draws nothing.
     */
    private fun fitLines(value: String, p: Paint, maxMm: Float, maxLines: Int): List<String> {
        val lines = wrap(value, p, maxMm)
        if (lines.size <= maxLines) return lines
        val kept = lines.take(maxLines - 1).toMutableList()
        kept.add(fit(lines.drop(maxLines - 1).joinToString(" "), p, maxMm))
        return kept
    }

    private fun fit(value: String, p: Paint, maxMm: Float): String {
        if (p.measureText(value) <= px(maxMm)) return value
        var cut = value
        while (cut.isNotEmpty() && p.measureText("$cut…") > px(maxMm)) cut = cut.dropLast(1)
        return "$cut…"
    }

    private fun money(value: Double) = formatMoney(value, invoice.money)
    private fun moneyLtr(value: Double) = ltr(formatMoney(value, invoice.money))

    // -------------------------------------------------------------------- layout

    /** Lays the sheet out once and hands back the operations that describe it. */
    fun layout(): SheetOps {
        ops.clear()
        val heightMm = if (paper == PaperSize.A4) a4() else receipt()
        return SheetOps(
            widthMm(paper), heightMm, ops.toList(), logoDataUrl(),
            font = style.font.cssFamily, weight = style.weight.css
        )
    }

    private var cachedLogo: String? = null

    /** The shop mark as a data URL, so the same sheet can be painted in a browser. */
    private fun logoDataUrl(): String? {
        val bitmap = logo ?: return null
        cachedLogo?.let { return it }
        val out = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        val encoded = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
        return ("data:image/png;base64," + encoded).also { cachedLogo = it }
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

        // The shop mark: how big it is comes from the size step, where it sits from the place step.
        // يمين and يسار keep the mark beside the name, with the name centred in what is left; وسط
        // puts the mark on its own line above the name, which is the only way it can be centred
        // without the two overlapping.
        val headTop = y
        var addressBottom = headTop
        val logoW = style.logoSize.a4W
        val logoH = style.logoSize.a4H
        val stacked = style.logoPlace == LogoPlace.CENTER
        val sideRoom = if (style.logo && !stacked) logoW + 6f else 0f
        var logoBottom = headTop
        if (style.logo) {
            val boxX = when (style.logoPlace) {
                LogoPlace.RIGHT -> right - logoW
                LogoPlace.LEFT -> left
                LogoPlace.CENTER -> left + (contentW - logoW) / 2f
            }
            if (logo != null) {
                val fit = fitted(logo.width, logo.height, logoW, logoH)
                ops.add(SheetOp.Image(boxX + fit[0], headTop + fit[1], fit[2], fit[3]))
            } else {
                ops.add(
                    SheetOp.Rect(
                        boxX, headTop, logoW, logoH, MUTED,
                        radius = 1.5f, stroke = true, strokeWidth = 0.3f, dashed = true
                    )
                )
                text("الشعار", boxX + logoW / 2f, headTop + logoH / 2f + 1f, paint(3f, MUTED), Align.CENTER)
            }
            logoBottom = headTop + logoH
        }
        val namePaint = paint(5.4f, ink, true)
        val linePaint = paint(3.2f, MUTED)
        val business = settings.businessName.ifBlank { invoice.type.title }
        val nameLeft = if (style.logo && style.logoPlace == LogoPlace.LEFT) left + sideRoom else left
        val nameWidth = contentW - sideRoom
        val nameCentre = nameLeft + nameWidth / 2f
        var ty = if (stacked) logoBottom + 5f else headTop + 5.6f
        wrap(business, namePaint, nameWidth).forEach {
            text(it, nameCentre, ty, namePaint, Align.CENTER)
            ty += 6.2f
        }
        if (style.address) {
            val centre = nameCentre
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
        addressBottom = maxOf(logoBottom, ty)
        y = addressBottom + 6f

        // The amount-due box, and the customer beside it.
        val boxW = 78f
        val boxH = 21f
        val boxTop = y
        if (style.amountBox) {
            stroke(right - boxW, boxTop, boxW, boxH, ink, 0.3f, 1f)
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
                text(label, right - 2f, rowTop + 4.7f, paint(3.1f, ink, true), Align.RIGHT)
                text(value, right - 32f, rowTop + 4.7f, paint(3.4f, ink, false, true), Align.RIGHT)
            }
        }
        var billBottom = boxTop
        if (invoice.customer.name.isNotBlank() || invoice.customer.phone.isNotBlank()) {
            var by = boxTop + 3.2f
            text("إلى", left + 60f, by, paint(3f, MUTED), Align.RIGHT)
            by += 5.2f
            text(invoice.customer.name.ifBlank { "بلا زبون" }, left + 60f, by, paint(4.4f, ink, true), Align.RIGHT)
            by += 4.8f
            if (invoice.customer.phone.isNotBlank()) {
                text(ltr(invoice.customer.phone), left + 60f, by, paint(3.2f, MUTED, false, true), Align.RIGHT)
                by += 4.4f
            }
            billBottom = by
        }
        y = maxOf(boxTop + if (style.amountBox) boxH else 0f, billBottom) + 8f

        // Items.
        // الصنف gets the width its words need, and الوصف gives it up: a printed invoice that cuts an
        // item's name hands the customer a document that names the wrong thing.
        val cols = floatArrayOf(46f, 58f, 28f, 16f, 42f)
        val headerH = 7.5f
        val rowH = 8.5f
        if (style.ruled) {
            fill(left, y, contentW, headerH, TINT)
            stroke(left, y, contentW, headerH, LINE)
        }
        val headerPaint = paint(3.2f, ink, true)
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

        val itemPaint = paint(3.4f, ink)
        val descPaint = paint(3f, MUTED)
        val numPaint = paint(3.3f, ink, false, true)
        // One line of text in a cell, and the room a row needs when it holds two of them. A row of
        // single lines is exactly the height it always was.
        val cellLineH = 4.4f
        invoice.items.forEach { item ->
            val nameLines = fitLines(item.name, itemPaint, cols[0] - 4f, 2)
            val descLines = fitLines(item.desc, descPaint, cols[1] - 4f, 2)
            val lines = maxOf(nameLines.size, descLines.size, 1)
            val height = maxOf(rowH, 5.5f + (lines - 1) * cellLineH + 3f)
            nameLines.forEachIndexed { index, line ->
                text(line, colX[0] - 2f, y + 5.5f + index * cellLineH, itemPaint, Align.RIGHT)
            }
            descLines.forEachIndexed { index, line ->
                text(line, colX[1] - 2f, y + 5.5f + index * cellLineH, descPaint, Align.RIGHT)
            }
            text(ltr(formatMoney(item.unitPrice, invoice.money)), colX[2] - cols[2] / 2f, y + 5.5f, numPaint, Align.CENTER)
            text(item.qty.toString(), colX[3] - cols[3] / 2f, y + 5.5f, numPaint, Align.CENTER)
            text(ltr(formatMoney(item.total, invoice.money)), colX[4] - cols[4] / 2f, y + 5.5f, numPaint, Align.CENTER)
            if (style.ruled) stroke(left, y, contentW, height, LINE) else line(left, y + height, right, y + height, LINE)
            if (style.ruled) {
                for (i in 1 until cols.size) line(colX[i], y, colX[i], y + height, LINE)
            }
            y += height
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
            stroke(totalsLeft, totalsTop, totalsW, totalRowH * rows.size, ink, 0.3f, 1f)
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
            val color = if (highlight) Color.WHITE else ink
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
            text("التوقيع", left + 55f, y - 2f, paint(3.2f, ink, true), Align.CENTER)
            y += 8f
        }
        if (style.terms && settings.termsText.isNotBlank()) {
            y += 4f
            text("شروط الفاتورة", 105f, y, paint(3.2f, ink, true), Align.CENTER)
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
            // The receipt header is one centred column: the place step moves the mark inside it and
            // the name stays centred under it, because a name squeezed beside the mark wraps here.
            val logoW = style.logoSize.mmW
            val logoH = style.logoSize.mmH
            val x = when (style.logoPlace) {
                LogoPlace.RIGHT -> left + contentW - logoW
                LogoPlace.LEFT -> left
                LogoPlace.CENTER -> left + contentW / 2f - logoW / 2f
            }
            if (logo != null) {
                val fit = fitted(logo.width, logo.height, logoW, logoH)
                ops.add(SheetOp.Image(x + fit[0], y + fit[1], fit[2], fit[3]))
            } else {
                ops.add(
                    SheetOp.Rect(
                        x, y, logoW, logoH, MUTED,
                        radius = 1f, stroke = true, strokeWidth = 0.25f, dashed = true
                    )
                )
                text("الشعار", x + logoW / 2f, y + logoH / 2f + 1f, paint(2.2f, MUTED), Align.CENTER)
            }
            y += logoH + 3f
        }

        val namePaint = paint(3.9f, ink, true)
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
            stroke(left, y, contentW, h * 3, ink, 0.25f, 0.8f)
            rows.forEachIndexed { index, (label, value) ->
                val rowTop = y + index * h
                fill(right - 26f, rowTop, 26f, h, TINT)
                if (index > 0) line(left, rowTop, right, rowTop, LINE)
                line(right - 26f, rowTop, right - 26f, rowTop + h, LINE)
                text(label, right - 1.5f, rowTop + 3.7f, paint(2.5f, ink, true), Align.RIGHT)
                text(value, right - 27.5f, rowTop + 3.7f, paint(2.7f, ink, false, true), Align.RIGHT)
            }
            y += h * 3 + 3f
        }

        if (invoice.customer.name.isNotBlank() || invoice.customer.phone.isNotBlank()) {
            text("إلى", right, y + 2.6f, paint(2.4f, MUTED), Align.RIGHT)
            y += 4f
            text(invoice.customer.name.ifBlank { "بلا زبون" }, right, y + 2.8f, paint(3.2f, ink, true), Align.RIGHT)
            y += 4.4f
            if (invoice.customer.phone.isNotBlank()) {
                text(ltr(invoice.customer.phone), right, y + 2.6f, paint(2.6f, MUTED, false, true), Align.RIGHT)
                y += 3.8f
            }
        }
        line(left, y + 1f, right, y + 1f, LINE, 0.3f)
        y += 4f

        val itemPaint = paint(3f, ink, true)
        val descPaint = paint(2.6f, MUTED)
        val numPaint = paint(2.6f, MUTED, false, true)
        val totalPaint = paint(3f, ink, true, true)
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
        if (style.ruled) stroke(left, totalsTop, contentW, rowH * rows.size, ink, 0.25f, 0.8f)
        rows.forEachIndexed { index, (label, value, last) ->
            val rowTop = totalsTop + index * rowH
            val highlight = last && style.paidRows
            if (highlight) fill(left, rowTop, contentW, rowH, style.bandColor.toInt())
            if (style.ruled && !highlight) fill(right - 26f, rowTop, 26f, rowH, TINT)
            if (index > 0) line(left, rowTop, right, rowTop, LINE)
            if (style.ruled) line(right - 26f, rowTop, right - 26f, rowTop + rowH, LINE)
            val color = if (highlight) Color.WHITE else ink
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
            text("التوقيع", left + contentW / 2f, y - 1.6f, paint(2.5f, ink, true), Align.CENTER)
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
