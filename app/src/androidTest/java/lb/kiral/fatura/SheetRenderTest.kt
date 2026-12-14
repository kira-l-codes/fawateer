package lb.kiral.fatura

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.pdf.SheetRenderer
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId

/**
 * Draws the sheet itself, with no screen in the way, and writes the images out. This is the same
 * renderer the PDF uses, so these files are what a printer would put on paper.
 */
@RunWith(AndroidJUnit4::class)
class SheetRenderTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val day: Long = LocalDate.of(2026, 12, 14)
        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun invoice(type: DocType, paid: Double = 0.0) = Invoice(
        type = type,
        number = 45,
        money = Money.USD,
        customer = Customer("بقالة الأمل", "+961 70 412 890"),
        items = listOf(
            LineItem("زيت زيتون بكر 1 لتر", 1, 15.0, "معصور على البارد، إنتاج بلدي"),
            LineItem("أرز بسمتي 5 كغ", 1, 12.5, "أرز بسمتي فاخر"),
            LineItem("سكر أبيض 2 كغ", 4, 3.2, "سكر ناعم معبأ"),
            LineItem("طحينة 800 غ", 1, 3.5, "طحينة بلدية")
        ),
        date = day,
        paid = paid
    )

    private fun settings(style: SheetStyle = SheetStyle()) = Settings(
        businessName = "مؤسسة التوزيع السريع",
        phone = "+961 71 234 567",
        address = "شارع الرياض، بناية النور\nصيدا، لبنان",
        sheet = style
    )

    private fun render(name: String, paper: PaperSize, invoice: Invoice, settings: Settings, pxPerMm: Float) {
        val sheet = SheetRenderer(context, invoice, settings, paper).layout()
        val bitmap = Bitmap.createBitmap(
            (sheet.widthMm * pxPerMm).toInt(),
            (sheet.heightMm * pxPerMm).toInt(),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val cairo = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.cairo)
            ?: android.graphics.Typeface.DEFAULT
        val mono = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.source_code_pro)
            ?: android.graphics.Typeface.MONOSPACE
        lb.kiral.fatura.pdf.SheetOpsPainter.paint(canvas, sheet, pxPerMm, cairo, mono)

        var ink = 0
        for (x in 0 until bitmap.width step 7) {
            for (y in 0 until bitmap.height step 7) {
                if (bitmap.getPixel(x, y) != Color.WHITE) ink++
            }
        }
        assertTrue("$name drew nothing", ink > 200)

        val dir = File(context.filesDir, "evidence").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun sheetsForTheEye() {
        render("sheet-a4-invoice", PaperSize.A4, invoice(DocType.INVOICE), settings(), 6f)
        render("sheet-80mm-invoice", PaperSize.RECEIPT_80, invoice(DocType.INVOICE), settings(), 9f)
        render("sheet-a4-quote", PaperSize.A4, invoice(DocType.QUOTE), settings(), 6f)
        render("sheet-80mm-quote", PaperSize.RECEIPT_80, invoice(DocType.QUOTE), settings(), 9f)
        render(
            "sheet-a4-paid",
            PaperSize.A4,
            invoice(DocType.INVOICE, paid = 20.0),
            settings(SheetStyle(paidRows = true)),
            6f
        )
        render(
            "sheet-80mm-plain",
            PaperSize.RECEIPT_80,
            invoice(DocType.INVOICE),
            settings(SheetStyle.of(SheetTemplate.PLAIN)),
            9f
        )
        render(
            "sheet-a4-modern",
            PaperSize.A4,
            invoice(DocType.INVOICE),
            settings(SheetStyle.of(SheetTemplate.MODERN)),
            6f
        )
    }

    /** The balance is المجموع minus what was paid, and never below zero. */
    @Test
    fun balanceFollowsThePaidAmount() {
        val unpaid = invoice(DocType.INVOICE)
        assertTrue("an unpaid invoice owes its whole total", unpaid.balance == unpaid.total)
        val part = invoice(DocType.INVOICE, paid = 20.0)
        assertTrue("a part payment lowers the balance", Math.abs(part.balance - (part.total - 20.0)) < 0.001)
        val over = invoice(DocType.INVOICE, paid = 999.0)
        assertTrue("an overpayment never prints a negative balance", over.balance == 0.0)
    }
}
