package lb.kiral.fatura.pdf

import android.content.Context
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.data.Settings
import java.io.File
import java.io.FileOutputStream

/**
 * Writes the sheet to a PDF.
 *
 * The drawing itself lives in [SheetRenderer], which the preview on the phone uses too, so the page
 * that comes out of the printer is the same drawing the salesman just looked at.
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
        val renderer = SheetRenderer(context, invoice, settings, paper)
        val widthMm = SheetRenderer.widthMm(paper)
        // Measured first, so an 80mm roll is exactly as tall as what it prints and an A4 page grows
        // rather than clipping a long invoice.
        val heightMm = renderer.render(null, PT_PER_MM)
        val document = PdfDocument()
        val info = PdfDocument.PageInfo.Builder(
            (widthMm * PT_PER_MM).toInt(),
            (heightMm * PT_PER_MM).toInt(),
            1
        ).create()
        val page = document.startPage(info)
        page.canvas.drawColor(Color.WHITE)
        renderer.render(page.canvas, PT_PER_MM)
        document.finishPage(page)
        FileOutputStream(file).use { output -> document.writeTo(output) }
        document.close()
    }
}
