package lb.kiral.fatura.pdf

import lb.kiral.fatura.SheetFont
import lb.kiral.fatura.SheetWeight
import kotlin.math.roundToLong

/**
 * One sheet, described as a neutral list of draw operations in millimetres.
 *
 * The layout is computed once, here, and then painted by whoever needs it: the Android canvas for
 * the preview, the same canvas for the PDF, and a browser canvas for the web page. Nothing else
 * decides where a word or a rule goes, so the three outputs cannot drift apart.
 *
 * The JSON is the interchange form. Numbers are rounded to three decimals so a Kotlin float and a
 * JavaScript double describe the same sheet identically.
 */
sealed class SheetOp {
    abstract fun json(builder: StringBuilder)

    data class Rect(
        val x: Float, val y: Float, val w: Float, val h: Float, val color: Int,
        val radius: Float = 0f, val stroke: Boolean = false, val strokeWidth: Float = 0.25f,
        val dashed: Boolean = false
    ) : SheetOp() {
        override fun json(builder: StringBuilder) {
            builder.append("{\"t\":\"rect\",\"x\":").append(n(x)).append(",\"y\":").append(n(y))
                .append(",\"w\":").append(n(w)).append(",\"h\":").append(n(h))
                .append(",\"c\":\"").append(hex(color)).append("\"")
            if (radius != 0f) builder.append(",\"r\":").append(n(radius))
            if (stroke) builder.append(",\"stroke\":true,\"sw\":").append(n(strokeWidth))
            if (dashed) builder.append(",\"dashed\":true")
            builder.append("}")
        }
    }

    data class Line(
        val x1: Float, val y1: Float, val x2: Float, val y2: Float, val color: Int, val width: Float
    ) : SheetOp() {
        override fun json(builder: StringBuilder) {
            builder.append("{\"t\":\"line\",\"x1\":").append(n(x1)).append(",\"y1\":").append(n(y1))
                .append(",\"x2\":").append(n(x2)).append(",\"y2\":").append(n(y2))
                .append(",\"c\":\"").append(hex(color)).append("\",\"w\":").append(n(width)).append("}")
        }
    }

    data class Text(
        val text: String, val x: Float, val y: Float, val sizeMm: Float, val color: Int,
        val bold: Boolean, val mono: Boolean, val align: String
    ) : SheetOp() {
        override fun json(builder: StringBuilder) {
            builder.append("{\"t\":\"text\",\"s\":\"").append(escape(text)).append("\",\"x\":").append(n(x))
                .append(",\"y\":").append(n(y)).append(",\"size\":").append(n(sizeMm))
                .append(",\"c\":\"").append(hex(color)).append("\"")
            if (bold) builder.append(",\"bold\":true")
            if (mono) builder.append(",\"mono\":true")
            builder.append(",\"align\":\"").append(align).append("\"}")
        }
    }

    /** The shop mark. The bytes travel with the sheet as a data URL, so the web page can paint it. */
    data class Image(val x: Float, val y: Float, val w: Float, val h: Float) : SheetOp() {
        override fun json(builder: StringBuilder) {
            builder.append("{\"t\":\"image\",\"x\":").append(n(x)).append(",\"y\":").append(n(y))
                .append(",\"w\":").append(n(w)).append(",\"h\":").append(n(h)).append("}")
        }
    }

    companion object {
        fun n(value: Float): String {
            val rounded = (value * 1000f).roundToLong() / 1000.0
            return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString()
            else rounded.toString()
        }

        fun hex(color: Int): String = String.format("#%08X", color)

        fun escape(value: String): String {
            val out = StringBuilder()
            value.forEach { ch ->
                when (ch) {
                    '"' -> out.append("\\\"")
                    '\\' -> out.append("\\\\")
                    '\n' -> out.append("\\n")
                    '\r' -> out.append("\\r")
                    '\t' -> out.append("\\t")
                    else -> if (ch < ' ') out.append(String.format("\\u%04x", ch.code)) else out.append(ch)
                }
            }
            return out.toString()
        }
    }
}

data class SheetOps(
    val widthMm: Float,
    val heightMm: Float,
    val ops: List<SheetOp>,
    val logo: String? = null,
    /** The typeface family, as the web page names it. */
    val font: String = SheetFont.ALMARAI.cssFamily,
    /** The weight the body of the sheet is set at; a heading is one step above it. */
    val weight: Int = SheetWeight.NORMAL.css
) {
    fun toJson(): String {
        val builder = StringBuilder()
        builder.append("{\"widthMm\":").append(SheetOp.n(widthMm))
            .append(",\"heightMm\":").append(SheetOp.n(heightMm))
            .append(",\"font\":\"").append(font).append("\",\"weight\":").append(weight)
        if (logo != null) builder.append(",\"logo\":\"").append(logo).append("\"")
        builder.append(",\"ops\":[")
        ops.forEachIndexed { index, op ->
            if (index > 0) builder.append(',')
            op.json(builder)
        }
        builder.append("]}")
        return builder.toString()
    }
}
