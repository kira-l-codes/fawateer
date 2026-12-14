package lb.kiral.fatura.pdf

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.res.ResourcesCompat
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.R
import lb.kiral.fatura.data.Settings
import java.io.File
import java.io.FileOutputStream

/**
 * Writes the sheet to a PDF.
 *
 * The layout is [SheetRenderer]'s, painted by [SheetOpsPainter]; the preview on the phone paints
 * the very same operations, so the page that comes out of the printer is the page he just looked at.
 */
object InvoicePdf {

    /** The closing line the design ends every document with. */
    const val FOOTER = "شكراً لتعاملكم معنا — الدفع نقداً عند الاستلام"

    /**
     * The closing line is printed once. When the note already carries it, as the note picker offers,
     * the footer is dropped rather than printing the same sentence twice on the sheet.
     */
    fun needsFooter(note: String): Boolean = !note.replace("\u0640", "").contains("شكراً لتعاملكم معنا")

    private const val PT_PER_MM = 72f / 25.4f

    fun write(context: Context, invoice: Invoice, settings: Settings, file: File, paper: PaperSize) {
        file.parentFile?.mkdirs()
        val sheet = SheetRenderer(context, invoice, settings, paper).layout()
        val document = PdfDocument()
        val info = PdfDocument.PageInfo.Builder(
            (sheet.widthMm * PT_PER_MM).toInt(),
            (sheet.heightMm * PT_PER_MM).toInt(),
            1
        ).create()
        val page = document.startPage(info)
        page.canvas.drawColor(Color.WHITE)
        val cairo = ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.DEFAULT
        val mono = ResourcesCompat.getFont(context, R.font.source_code_pro) ?: Typeface.MONOSPACE
        SheetOpsPainter.paint(page.canvas, sheet, PT_PER_MM, cairo, mono)
        document.finishPage(page)
        FileOutputStream(file).use { output -> document.writeTo(output) }
        document.close()
    }
}
