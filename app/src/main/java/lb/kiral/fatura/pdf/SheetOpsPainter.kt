package lb.kiral.fatura.pdf

import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Base64

/**
 * Paints a [SheetOps] onto an Android canvas. It decides nothing about the layout: every position
 * and every string came from the layout, so this and the browser painter can only differ in how a
 * primitive is rendered, never in where it goes.
 */
object SheetOpsPainter {

    fun paint(
        canvas: Canvas,
        sheet: SheetOps,
        pxPerMm: Float,
        faces: List<Typeface>,
        mono: Typeface
    ) {
        val logo = sheet.logo?.let { decode(it) }
        sheet.ops.forEach { op ->
            when (op) {
                is SheetOp.Rect -> {
                    val paint = Paint().apply {
                        isAntiAlias = true
                        color = op.color
                        if (op.stroke) {
                            style = Paint.Style.STROKE
                            strokeWidth = op.strokeWidth * pxPerMm
                        }
                        if (op.dashed) pathEffect = DashPathEffect(floatArrayOf(1.2f * pxPerMm, 1.2f * pxPerMm), 0f)
                    }
                    val rect = RectF(
                        op.x * pxPerMm, op.y * pxPerMm,
                        (op.x + op.w) * pxPerMm, (op.y + op.h) * pxPerMm
                    )
                    if (op.radius > 0f) canvas.drawRoundRect(rect, op.radius * pxPerMm, op.radius * pxPerMm, paint)
                    else canvas.drawRect(rect, paint)
                }
                is SheetOp.Line -> canvas.drawLine(
                    op.x1 * pxPerMm, op.y1 * pxPerMm, op.x2 * pxPerMm, op.y2 * pxPerMm,
                    Paint().apply {
                        isAntiAlias = true
                        color = op.color
                        strokeWidth = op.width * pxPerMm
                    }
                )
                is SheetOp.Text -> {
                    val paint = Paint().apply {
                        isAntiAlias = true
                        textSize = op.sizeMm * pxPerMm
                        color = op.color
                        typeface = if (op.mono) mono else faces[
                            (SheetFonts.stepOf(sheet.weight) + if (op.bold) 1 else 0).coerceAtMost(2)
                        ]
                        textAlign = when (op.align) {
                            "left" -> Paint.Align.LEFT
                            "center" -> Paint.Align.CENTER
                            else -> Paint.Align.RIGHT
                        }
                    }
                    canvas.drawText(op.text, op.x * pxPerMm, op.y * pxPerMm, paint)
                }
                is SheetOp.Image -> if (logo != null) {
                    canvas.drawBitmap(
                        logo, null,
                        RectF(
                            op.x * pxPerMm, op.y * pxPerMm,
                            (op.x + op.w) * pxPerMm, (op.y + op.h) * pxPerMm
                        ),
                        Paint().apply { isAntiAlias = true }
                    )
                }
            }
        }
    }

    private fun decode(dataUrl: String) = runCatching {
        val comma = dataUrl.indexOf(',')
        val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}
