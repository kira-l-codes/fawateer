package lb.kiral.fatura

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.pdf.SheetRenderer
import org.junit.Assert.assertEquals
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

    private fun settings(style: SheetStyle = SheetStyle(), logoPath: String = "") = Settings(
        businessName = "مؤسسة التوزيع السريع",
        phone = "+961 71 234 567",
        address = "شارع الرياض، بناية النور\nصيدا، لبنان",
        sheet = style,
        logoPath = logoPath
    )

    /**
     * A shop mark on disk: a solid block with a disc in it, so the drawn size and the drawn shape can
     * be read off the page rather than guessed at.
     */
    private fun logoFile(name: String, width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = android.graphics.Paint().apply { isAntiAlias = true }
        paint.color = Color.rgb(18, 38, 58)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.color = Color.rgb(192, 86, 33)
        canvas.drawCircle(width / 2f, height / 2f, height / 2.5f, paint)
        val file = File(context.filesDir, name)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    private fun render(name: String, paper: PaperSize, invoice: Invoice, settings: Settings, pxPerMm: Float) {
        val sheet = SheetRenderer(context, invoice, settings, paper).layout()
        val bitmap = Bitmap.createBitmap(
            (sheet.widthMm * pxPerMm).toInt(),
            (sheet.heightMm * pxPerMm).toInt(),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val faces = lb.kiral.fatura.pdf.SheetFonts.faces(context, settings.sheet.font)
        val mono = lb.kiral.fatura.pdf.SheetFonts.mono(context)
        lb.kiral.fatura.pdf.SheetOpsPainter.paint(canvas, sheet, pxPerMm, faces, mono)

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

    /**
     * The three type choices reach the page itself: the family and the weight the sheet was set in,
     * and the ink its words are printed in. The default ink is the navy every sheet started with, so
     * a chosen ink that never appears would mean the setting was dropped somewhere on the way.
     */
    @Test
    fun theChosenTypeIsWhatTheSheetIsSetIn() {
        val purple = 0xFF5B3A8A
        val style = SheetStyle(font = SheetFont.ZAIN, weight = SheetWeight.BOLD, ink = purple)
        val sheet = SheetRenderer(context, invoice(DocType.INVOICE), settings(style), PaperSize.A4).layout()
        assertEquals("the family travels with the sheet", "Zain", sheet.font)
        assertEquals("the weight travels with the sheet", 900, sheet.weight)
        val words = sheet.ops.filterIsInstance<lb.kiral.fatura.pdf.SheetOp.Text>()
        assertTrue("no word is printed in the chosen ink", words.any { it.color == purple.toInt() })
        assertTrue("no word is printed in the old navy", words.none { it.color == 0xFF12263A.toInt() })
        render("sheet-a4-zain-bold-purple", PaperSize.A4, invoice(DocType.INVOICE), settings(style), 6f)
    }

    /**
     * The shop mark is fitted into the header box in its own shape, at the width the box allows, on
     * both paper sizes. A wide mark squeezed into a square is a mark that prints too small to read,
     * which is what came back from a printed invoice.
     */
    @Test
    fun theLogoFillsItsBoxAndKeepsItsShape() {
        val wide = logoFile("logo-wide.png", 800, 200)
        val square = logoFile("logo-square.png", 300, 300)

        val a4 = SheetRenderer(context, invoice(DocType.INVOICE), settings(SheetStyle(), wide.absolutePath), PaperSize.A4).layout()
        val wideMark = a4.ops.filterIsInstance<lb.kiral.fatura.pdf.SheetOp.Image>().single()
        assertEquals("a 4:1 mark takes the whole width of the box", 36f, wideMark.w, 0.01f)
        assertEquals("and keeps its own ratio", 9f, wideMark.h, 0.01f)

        val a4Square = SheetRenderer(context, invoice(DocType.INVOICE), settings(SheetStyle(), square.absolutePath), PaperSize.A4).layout()
        val squareMark = a4Square.ops.filterIsInstance<lb.kiral.fatura.pdf.SheetOp.Image>().single()
        assertEquals("a square mark is as tall as the box", 22f, squareMark.h, 0.01f)
        assertEquals("and no wider than that", 22f, squareMark.w, 0.01f)

        val receipt = SheetRenderer(context, invoice(DocType.INVOICE), settings(SheetStyle(), wide.absolutePath), PaperSize.RECEIPT_80).layout()
        val receiptMark = receipt.ops.filterIsInstance<lb.kiral.fatura.pdf.SheetOp.Image>().single()
        assertEquals("the 80mm mark takes the width of its box", 28f, receiptMark.w, 0.01f)
        assertEquals("and keeps its own ratio", 7f, receiptMark.h, 0.01f)

        render("logo-a4-wide", PaperSize.A4, invoice(DocType.INVOICE), settings(SheetStyle(), wide.absolutePath), 6f)
        render("logo-80mm-wide", PaperSize.RECEIPT_80, invoice(DocType.INVOICE), settings(SheetStyle(), wide.absolutePath), 9f)
    }

    /**
     * Every size step and every place step, drawn: the mark's rectangle and where the shop name
     * starts, on both papers. These are the numbers the eye is then used to confirm in the images.
     */
    @Test
    fun theSizeAndPlaceStepsMoveTheMarkAndNothingElse() {
        val wide = logoFile("logo-wide.png", 800, 200)

        fun mark(style: SheetStyle, paper: PaperSize) =
            SheetRenderer(context, invoice(DocType.INVOICE), settings(style, wide.absolutePath), paper)
                .layout().ops.filterIsInstance<lb.kiral.fatura.pdf.SheetOp.Image>().single()

        val small = mark(SheetStyle(logoSize = LogoSize.SMALL), PaperSize.A4)
        assertEquals("صغير is 26mm wide", 26f, small.w, 0.01f)
        assertEquals("and keeps its shape", 6.5f, small.h, 0.01f)
        val medium = mark(SheetStyle(), PaperSize.A4)
        assertEquals("متوسط is 36mm wide", 36f, medium.w, 0.01f)
        val large = mark(SheetStyle(logoSize = LogoSize.LARGE), PaperSize.A4)
        assertEquals("كبير is 46mm wide", 46f, large.w, 0.01f)

        assertEquals("يمين sits at the right margin", 164f, medium.x, 0.01f)
        assertEquals("يسار sits at the left margin", 10f, mark(SheetStyle(logoPlace = LogoPlace.LEFT), PaperSize.A4).x, 0.01f)
        assertEquals("وسط sits centred", 87f, mark(SheetStyle(logoPlace = LogoPlace.CENTER), PaperSize.A4).x, 0.01f)

        // On the 80mm receipt the same three steps are smaller and the name stays under the mark.
        val receiptSmall = mark(SheetStyle(logoSize = LogoSize.SMALL), PaperSize.RECEIPT_80)
        assertEquals("صغير on 80mm is 20mm wide", 20f, receiptSmall.w, 0.01f)
        assertEquals("متوسط on 80mm is 28mm wide", 28f, mark(SheetStyle(), PaperSize.RECEIPT_80).w, 0.01f)
        assertEquals("كبير on 80mm is 36mm wide", 36f, mark(SheetStyle(logoSize = LogoSize.LARGE), PaperSize.RECEIPT_80).w, 0.01f)
        assertEquals("يمين on 80mm is the right edge of the column", 48f, mark(SheetStyle(logoPlace = LogoPlace.RIGHT), PaperSize.RECEIPT_80).x, 0.01f)
        assertEquals("وسط on 80mm is centred in the column", 26f, mark(SheetStyle(logoPlace = LogoPlace.CENTER), PaperSize.RECEIPT_80).x, 0.01f)

        // The pages themselves, so the sizes and places can be looked at rather than trusted.
        listOf(LogoSize.SMALL, LogoSize.MEDIUM, LogoSize.LARGE).forEach { size ->
            render("logo-a4-size-" + size.name.lowercase(), PaperSize.A4, invoice(DocType.INVOICE),
                settings(SheetStyle(logoSize = size), wide.absolutePath), 6f)
            render("logo-80mm-size-" + size.name.lowercase(), PaperSize.RECEIPT_80, invoice(DocType.INVOICE),
                settings(SheetStyle(logoSize = size, logoPlace = LogoPlace.CENTER), wide.absolutePath), 9f)
        }
        listOf(LogoPlace.LEFT, LogoPlace.CENTER).forEach { place ->
            render("logo-a4-place-" + place.name.lowercase(), PaperSize.A4, invoice(DocType.INVOICE),
                settings(SheetStyle(logoPlace = place), wide.absolutePath), 6f)
        }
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
