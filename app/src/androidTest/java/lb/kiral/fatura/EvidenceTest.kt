package lb.kiral.fatura

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.data.Store
import lb.kiral.fatura.pdf.PdfActions
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Produces the evidence for a build: a capture of every screen and a real PDF at both paper sizes,
 * all written to the app's external files folder so CI can pull them out and a person can look at them.
 */
@RunWith(AndroidJUnit4::class)
class EvidenceTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun evidenceDir(): File =
        File(context.getExternalFilesDir(null), "evidence").apply { mkdirs() }

    private fun capture(name: String) {
        rule.waitForIdle()
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(evidenceDir(), "$name.png")).use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
    }

    @Test
    fun captureEveryScreenAndBothPdfSizes() {
        capture("1-builder")

        rule.onAllNodesWithText("بلا ملاحظة").onFirst().performClick()
        capture("2-notes-picker")
        rule.onAllNodesWithText("إغلاق").onFirst().performClick()

        rule.onNodeWithText("اختيار زبون").performClick()
        capture("3-customer-picker")
        rule.onNodeWithText("رجوع").performClick()

        rule.onNodeWithText("معاينة فاتورة").performClick()
        capture("4-preview-a4")
        rule.onNodeWithText("80mm").performClick()
        capture("5-preview-80mm")

        rule.onNodeWithText("مشاركة PDF").performClick()
        Thread.sleep(1500)
        capture("6-share-sheet")
        Espresso.pressBack()
        Thread.sleep(800)

        rule.onNodeWithText("طباعة").performClick()
        Thread.sleep(2000)
        capture("7-print-dialog")
        Espresso.pressBack()
        Thread.sleep(800)

        rule.onNodeWithText("حفظ").performClick()
        capture("8-saved-list")

        rule.onNodeWithText("فاتورة جديدة").performClick()
        rule.onNodeWithText("الإعدادات").performClick()
        capture("9-settings")

        val invoice = Sample.invoice()
        val settings = Store(context.filesDir).loadSettings()
        val a4 = PdfActions.write(context.filesDir, invoice, settings, PaperSize.A4)
        val receipt = PdfActions.write(context.filesDir, invoice, settings, PaperSize.RECEIPT_80)
        listOf("a4" to a4, "80mm" to receipt).forEach { (label, file) ->
            File(evidenceDir(), "invoice-$label.pdf").writeBytes(file.readBytes())
            val head = file.inputStream().use { input -> ByteArray(5).also { input.read(it) } }
            assertTrue("$label starts with a PDF header", String(head) == "%PDF-")
        }
        capture("10-done")
    }

    companion object {
        @BeforeClass
        @JvmStatic
        fun seedThePhone() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val store = Store(context.filesDir)

            val logo = File(context.filesDir, "logo.bin")
            val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.rgb(20, 36, 59))
            val paint = Paint().apply {
                color = Color.rgb(196, 85, 31)
                isAntiAlias = true
                textSize = 120f
            }
            canvas.drawText("م", 60f, 170f, paint)
            FileOutputStream(logo).use { output -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, output) }

            store.saveSettings(
                Settings(
                    businessName = "مؤسسة التوزيع السريع",
                    phone = "+961 71 234 567",
                    logoPath = logo.absolutePath
                )
            )
            store.saveCustomer(Customer("بقالة الأمل", "+961 70 412 890"))
            store.saveInvoice(Sample.invoice())
        }
    }
}

object Sample {
    fun invoice(): Invoice = Invoice(
        type = DocType.INVOICE,
        number = 42,
        money = Money.USD,
        customer = Customer("بقالة الأمل", "+961 70 412 890"),
        items = listOf(
            LineItem("زيت زيتون بكر 1 لتر", 4, 15.0),
            LineItem("أرز بسمتي 5 كغ", 6, 12.5),
            LineItem("شاي سيلاني 400 غ", 3, 5.0)
        ),
        discount = 5.0,
        note = "شكراً لتعاملكم معنا — الدفع نقداً عند الاستلام"
    )
}
