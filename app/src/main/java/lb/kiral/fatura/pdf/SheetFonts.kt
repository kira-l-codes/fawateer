package lb.kiral.fatura.pdf

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import lb.kiral.fatura.R
import lb.kiral.fatura.SheetFont
import lb.kiral.fatura.SheetWeight

/**
 * The typefaces the sheet can be set in.
 *
 * Every family ships three real files, one for each step of [SheetWeight], so a heavier sheet is a
 * heavier drawing of the letters and never an outline stretched by the paint. A heading is one step
 * above the sheet's own weight, and the heaviest step is where that stops.
 */
object SheetFonts {

    private val FILES: Map<SheetFont, List<Int>> = mapOf(
        SheetFont.ALMARAI to listOf(R.font.almarai_regular, R.font.almarai_bold, R.font.almarai_heavy),
        SheetFont.CAIRO to listOf(R.font.cairo, R.font.cairo_bold, R.font.cairo_heavy),
        SheetFont.ZAIN to listOf(R.font.zain_regular, R.font.zain_bold, R.font.zain_heavy)
    )

    /** The three steps of one family, lightest first. */
    fun faces(context: Context, font: SheetFont): List<Typeface> =
        FILES.getValue(font).map { ResourcesCompat.getFont(context, it) ?: Typeface.DEFAULT }

    /** The step a word is drawn at: the sheet's own weight, one step heavier for a heading. */
    fun step(weight: SheetWeight, bold: Boolean): Int =
        (weight.ordinal + if (bold) 1 else 0).coerceAtMost(2)

    /** The same step, read back from the weight written into a [SheetOps] sheet. */
    fun stepOf(cssWeight: Int): Int = when {
        cssWeight >= 900 -> 2
        cssWeight >= 700 -> 1
        else -> 0
    }

    fun mono(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.source_code_pro) ?: Typeface.MONOSPACE
}
