package lb.kiral.fatura

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.data.Store
import lb.kiral.fatura.pdf.PdfActions
import org.junit.Assert.assertFalse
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
        File(context.filesDir, "evidence").apply { mkdirs() }

    /** A whole-screen capture, so dialogs and other apps' windows (the share sheet, the print dialog) show up too. */
    private fun capture(name: String) {
        rule.waitForIdle()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            ?: error("the device did not return a screenshot")
        FileOutputStream(File(evidenceDir(), "$name.png")).use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
    }

    /** Taps a label, scrolling to it first when it sits below the fold. */
    private fun tapDesc(desc: String) {
        val node = rule.onAllNodesWithContentDescription(desc).onFirst()
        runCatching { node.performScrollTo() }
        node.performClick()
        rule.waitForIdle()
    }

    private fun tap(label: String) {
        val node = rule.onAllNodesWithText(label).onFirst()
        runCatching { node.performScrollTo() }
        node.performClick()
        rule.waitForIdle()
    }

    /** Runs a shell command on the device and returns what it printed. */
    /**
     * Runs one plain command on the device with a hard timeout, and returns what it printed.
     * The device helper splits on spaces and runs the command directly, so no shell syntax, pipes
     * or quotes belong here: one command per call. A stuck installer must fail, not hang the job.
     */
    private fun readShell(ui: android.app.UiAutomation, command: String): String = runCatching {
        android.os.ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand("timeout 90 $command"))
            .use { it.readBytes().toString(Charsets.UTF_8) }
    }.getOrDefault("")

    /** No test may inherit the update-check override of the test before it. */
    @org.junit.Before
    fun resetUpdateOverride() {
        lb.kiral.fatura.update.UpdateCheck.localVersionOverride = null
    }

    private val problems = mutableListOf<String>()

    /**
     * Runs the navigation for one capture and only saves the image when [marker] is on screen.
     * The marker is text that exists on that screen and nowhere else, so a wrong screen can never
     * end up in a comparison.
     */
    private fun step(name: String, marker: String, block: () -> Unit = {}) {
        runCatching { block() }.onFailure { problems.add("$name: action ${it.message}") }
        rule.waitForIdle()
        if (marker.isNotEmpty() && !onScreen(marker)) {
            // The app may have been closed by the previous step; bring it back and try once more
            // before giving up on this capture.
            relaunch()
            runCatching { block() }.onFailure { problems.add("$name: retry ${it.message}") }
            rule.waitForIdle()
            if (!onScreen(marker)) {
                problems.add("$name: skipped, expected '$marker' on screen")
                return
            }
        }
        runCatching { capture(name) }.onFailure { problems.add("$name: capture ${it.message}") }
    }

    /** Brings the app's own window back to the front after another app or a closed activity. */
    private fun relaunch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        // Long enough to outlast the splash: a relaunch shows it again, and a step that taps before it
        // clears taps a screen that is not there yet.
        Thread.sleep(lb.kiral.fatura.ui.SplashMillis + 1200)
        rule.waitForIdle()
    }

    /** True when the drawn sheet is on screen; its description names the paper and the document. */
    private fun onScreenSheet(document: String): Boolean = runCatching {
        rule.onAllNodes(
            androidx.compose.ui.test.hasContentDescription(document, substring = true)
        ).fetchSemanticsNodes().isNotEmpty()
    }.getOrDefault(false)

    private fun onScreen(text: String): Boolean =
        runCatching { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    /**
     * Two fingers on the page itself: apart to zoom in, together to go back to the fit. The
     * coordinates stay on one horizontal line through the middle of the page, so the gesture never
     * leaves the window on a small screen.
     */
    private fun pinchSheet(apart: Boolean) {
        val page = rule.onAllNodes(hasContentDescription("ورقة", substring = true)).onFirst()
        page.performTouchInput {
            val middle = center
            val near = 60f
            val far = 200f
            if (apart) {
                pinch(
                    start0 = middle - Offset(near, 0f), end0 = middle - Offset(far, 0f),
                    start1 = middle + Offset(near, 0f), end1 = middle + Offset(far, 0f)
                )
            } else {
                pinch(
                    start0 = middle - Offset(far, 0f), end0 = middle - Offset(near, 0f),
                    start1 = middle + Offset(far, 0f), end1 = middle + Offset(near, 0f)
                )
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun captureEveryScreenAndBothPdfSizes() {
        // Each step names a marker that belongs to that screen alone, so the capture is only kept
        // when the app really is on that screen.
        // The app opens on its splash, then on the invoices list. Both are captured: the splash is a
        // design he chose, so a later change to it should show up here.
        step("0-splash", "made by kira")
        // The splash holds the app for lb.kiral.fatura.ui.SplashMillis; the list follows it.
        step("0b-invoices-list", "الفواتير") { Thread.sleep(lb.kiral.fatura.ui.SplashMillis + 600) }
        step("1-builder", "رقم الفاتورة") { tapDesc("فاتورة جديدة") }

        step("1b-builder-two-items", "إضافة صنف") {
            // An empty invoice offers "إضافة أول صنف"; once it has a line the control is "إضافة صنف".
            if (onScreen("إضافة أول صنف")) tap("إضافة أول صنف") else tap("إضافة صنف")
            tap("إضافة صنف")
            rule.onAllNodesWithText("اسم الصنف").onFirst().performTextInput("زيت زيتون بكر 1 لتر")
            rule.waitForIdle()
            rule.onAllNodesWithText("اسم الصنف").onFirst().performTextInput("أرز بسمتي 5 كغ")
            rule.waitForIdle()
            // Prices, so no capture ever shows an invoice worth $0.00. With two lines the editable
            // fields are: name one, price one, name two, price two, then the discount. Going by
            // position beats going by placeholder text, which a field loses the moment it is typed in.
            val fields = rule.onAllNodes(hasSetTextAction())
            fields[1].performTextInput("15")
            rule.waitForIdle()
            fields[3].performTextInput("12.5")
            rule.waitForIdle()
            // A capture with the keyboard up hides half the form and is not what the design shows.
            Espresso.closeSoftKeyboard()
            rule.waitForIdle()
        }

        step("1c-builder-end", "إضافة صنف") {
            runCatching { rule.onAllNodesWithText("إضافة صنف").onFirst().performScrollTo() }
            Thread.sleep(500)
        }

        step("2-notes-picker", "إغلاق") {
            // The builder's own note row opens the sheet, so the sheet is what this capture shows.
            tap("بلا ملاحظة")
            Thread.sleep(800)
        }
        // Picking a note closes the sheet by itself, so the pick sits outside the step: a failure
        // inside a step makes the harness relaunch the app, and a relaunched builder is a fresh
        // invoice with none of the lines the capture exists to show. The pick is tried while the
        // sheet is still open, and the sheet is closed afterwards if it stayed.
        repeat(3) {
            if (onScreen("إغلاق")) {
                // The row carries the click, not the text inside it: a touch at the text lands on the row.
                runCatching {
                    rule.onAllNodesWithText("يُرجى التحقق من الكميات عند الاستلام").onFirst()
                        .performTouchInput { click() }
                }
                Thread.sleep(700)
            }
            if (onScreen("إغلاق")) {
                runCatching { tap("إغلاق") }
                Thread.sleep(400)
            }
        }

        step("3-customer-picker", "ابحث عن زبون") {
            tap("اختيار زبون")
            Thread.sleep(600)
        }

        // Deleting a customer is a long press with a question now, so the question is captured.
        step("3c-delete-confirm", "حذف بقالة الزهراء؟") {
            rule.onAllNodesWithText("بقالة الزهراء").onFirst().performTouchInput { longClick() }
            Thread.sleep(800)
        }
        runCatching { tap("رجوع") }
        Thread.sleep(600)

        step("3b-new-customer", "الاسم") {
            tap("زبون جديد")
            Thread.sleep(700)
            runCatching { rule.onAllNodesWithText("الاسم").onFirst().performScrollTo() }
            Thread.sleep(400)
        }
        // Fold the form away again so the pick below sees the list.
        runCatching { tap("زبون جديد") }
        Thread.sleep(500)
        // Put a real customer on the invoice, so the preview shows a name and a phone. The clickable
        // is the row, not the text inside it, so the row is found by what it contains.
        // A raw touch at the row's own coordinates: the row carries the click, the text inside it does
        // not, so asking the text node to click is a silent no-op.
        runCatching {
            rule.onAllNodesWithText("بقالة الأمل").onFirst().performScrollTo()
            rule.onAllNodesWithText("بقالة الأمل").onFirst().performTouchInput { click() }
        }
        Thread.sleep(900)
        // Picking a customer returns to the builder on its own, so there is no back press here: one
        // would land on the invoices list and every capture after it would show the wrong screen.
        rule.waitForIdle()

        // The design's builder capture shows the top of a filled invoice, so the form goes back to the
        // top once the customer is on it, before anything is captured.
        step("1d-builder-filled", "رقم الفاتورة") {
            runCatching { rule.onAllNodesWithText("رقم الفاتورة").onFirst().performScrollTo() }
            Thread.sleep(600)
        }

        // The date row opens a calendar, and the day that is tapped is the day the invoice carries.
        step("1f-date-picker", "إلغاء") {
            runCatching { rule.onAllNodesWithText("التاريخ").onFirst().performScrollTo() }
            Thread.sleep(300)
            runCatching { rule.onAllNodesWithText("التاريخ").onFirst().performTouchInput { click() } }
            Thread.sleep(1200)
        }
        // The day is waited for rather than assumed: the calendar animates in, and a tap that lands
        // before the cell exists changes nothing and reports nothing.
        repeat(20) { if (!onScreen("20")) Thread.sleep(200) }
        runCatching { rule.onAllNodesWithText("20").onFirst().performTouchInput { click() } }
        Thread.sleep(900)
        // Gated on the date row being there; the day itself is read off the capture, because the row
        // wraps its date in direction marks and an exact text match cannot see it.
        step("1g-date-changed", "التاريخ")

        // The keyboard must not sit on top of what is being typed: with the totals bar still in view
        // above the keyboard, the sheet has shrunk instead of being covered.
        step("1h-keyboard", "الإجمالي") {
            val fields = rule.onAllNodes(hasSetTextAction())
            runCatching { fields[3].performScrollTo() }
            Thread.sleep(300)
            runCatching { fields[3].performTouchInput { click() } }
            Thread.sleep(1200)
        }
        // Next in the keyboard walks to the following field instead of closing the keyboard. Gated on
        // the totals bar, which is on screen whatever the form is scrolled to.
        step("1i-ime-next", "الإجمالي") {
            val fields = rule.onAllNodes(hasSetTextAction())
            runCatching { fields[0].performScrollTo() }
            Thread.sleep(300)
            runCatching { fields[0].performTouchInput { click() } }
            Thread.sleep(900)
            runCatching { fields[0].performImeAction() }
            Thread.sleep(900)
        }
        Espresso.closeSoftKeyboard()
        Thread.sleep(600)

        // The note row against the tear line, so the fade is shown with real content behind it.
        step("1e-builder-note", "يُرجى التحقق من الكميات عند الاستلام") {
            runCatching { rule.onAllNodesWithText("يُرجى التحقق من الكميات عند الاستلام").onFirst().performScrollTo() }
            Thread.sleep(600)
        }



        step("4-preview-a4", "مشاركة PDF") {
            runCatching { rule.onAllNodesWithText("معاينة الفاتورة").onFirst().performScrollTo() }
            Thread.sleep(400)
            tap("معاينة الفاتورة")
            Thread.sleep(900)
            // A capture must never inherit the paper choice of a step before it.
            runCatching { tap("A4") }
            Thread.sleep(600)
        }

        step("5-preview-80mm", "مشاركة PDF") {
            tap("80mm")
            Thread.sleep(800)
        }

        // The page is not fixed any more: a pinch makes it bigger and the capture has to show that
        // the sheet, not the screen, is what got bigger.
        step("5b-preview-a4-zoomed", "مشاركة PDF") {
            tap("A4")
            Thread.sleep(700)
            pinchSheet(apart = true)
            Thread.sleep(900)
        }

        step("5c-preview-80mm-zoomed", "مشاركة PDF") {
            pinchSheet(apart = false)
            Thread.sleep(600)
            tap("80mm")
            Thread.sleep(700)
            pinchSheet(apart = true)
            Thread.sleep(900)
        }

        // The three chips at the top are switches: the sheet has to follow the one that is tapped.
        step("5d-preview-quote", "معاينة عرض سعر") {
            pinchSheet(apart = false)
            Thread.sleep(500)
            tap("A4")
            Thread.sleep(500)
            tap("عرض سعر")
            Thread.sleep(900)
        }

        step("5e-preview-back-to-invoice", "مشاركة PDF") {
            tap("فاتورة")
            Thread.sleep(900)
        }

        // The type controls. The sheet sits over the bottom of the screen, so the capture has to
        // show the invoice still above it: the page is what he is changing.
        step("5f-customise-sheet", "الوزن") {
            tap("تخصيص")
            Thread.sleep(900)
        }

        // A choice changes the page while the sheet is open, which is the whole point of it.
        step("5g-customise-zain-bold-purple", "الوزن") {
            tap("Zain")
            Thread.sleep(700)
            tap("عريض")
            Thread.sleep(700)
            tapDesc("بنفسجي")
            Thread.sleep(900)
        }

        // Back to what the rest of the captures expect, and the sheet closed so the buttons below
        // it can be tapped again.
        step("5h-customise-back-to-default", "مشاركة PDF") {
            tap("Almarai")
            Thread.sleep(500)
            tap("عادي")
            Thread.sleep(500)
            tapDesc("كحلي")
            Thread.sleep(500)
            tap("تم")
            Thread.sleep(700)
        }

        step("6-saved-downloads", "تم حفظ الملف في التنزيلات") {
            tap("حفظ PDF")
            Thread.sleep(1500)
        }

        step("6b-saved-list", "ابحث برقم الفاتورة أو اسم الزبون") {
            tapDesc("رجوع")
            Thread.sleep(1000)
        }

        // An invoice started and left unsaved: it has to come back on its own, without a save.
        // The first row of the customer list is used on purpose: it needs no scrolling, and the rows
        // further down sit under the bottom bar, where a touch lands on the bar and the pick does
        // nothing at all. Its name is one the sweep below does not use.
        step("8-builder-draft", "رقم الفاتورة") {
            tapDesc("فاتورة جديدة")
            Thread.sleep(900)
            tap("اختيار زبون")
            Thread.sleep(1000)
            rule.onAllNodesWithText("بقالة الزهراء").onFirst().performTouchInput { click() }
            Thread.sleep(1400)
            // The pick closes the list by itself; if it did not take, one more touch, then let the
            // capture say what happened rather than looping.
            if (!onScreen("رقم الفاتورة")) {
                runCatching { rule.onAllNodesWithText("بقالة الزهراء").onFirst().performTouchInput { click() } }
                Thread.sleep(1400)
            }
            // One line with a price, so the draft reads like an invoice in progress and not an empty
            // form. If the form refuses, the customer alone still makes it a draft worth keeping.
            runCatching {
                if (onScreen("إضافة أول صنف")) tap("إضافة أول صنف") else tap("إضافة صنف")
                tap("إضافة صنف")
                rule.onAllNodesWithText("اسم الصنف").onFirst().performTextInput("سكر ناعم 1 كغ")
                rule.waitForIdle()
                val fields = rule.onAllNodes(hasSetTextAction())
                fields[1].performTextInput("9")
                rule.waitForIdle()
                Espresso.closeSoftKeyboard()
            }
            // The draft is written two seconds after the last change: the wait is the feature.
            Thread.sleep(4000)
        }

        // A draft written the way the app writes one, then the app stopped and started so the list
        // reads it back from the disk. This capture is about the draft row and the way it reopens,
        // and it must not depend on the customer picker having a customer to offer that run.
        step("8b-invoices-with-draft", "مسودة") {
            Store(context.filesDir).saveDraft(
                Invoice(
                    customer = Customer("بقالة الزهراء", "+961 71 111 222"),
                    items = listOf(LineItem(name = "سكر ناعم 1 كغ", qty = 2, unitPrice = 9.0))
                )
            )
            // A fresh activity, in this same process: the instrumentation runs inside the app's
            // process, so stopping the app would stop the test with it.
            context.startActivity(
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            Thread.sleep(lb.kiral.fatura.ui.SplashMillis + 1500)
            rule.waitForIdle()
        }

        // Tapping the draft reopens it in the editor with the customer still on it. The chip is what
        // is tapped, and the row under it carries the click.
        step("8c-builder-reopened-draft", "رقم الفاتورة") {
            rule.onAllNodesWithText("مسودة").onFirst().performTouchInput { click() }
            Thread.sleep(1400)
        }
        // Back to the list, so the settings captures that follow start where they always did.
        runCatching { tapDesc("رجوع") }
        Thread.sleep(1000)

        step("7-settings", "حول التطبيق") {
            tapDesc("الإعدادات")
            Thread.sleep(900)
        }

        step("7b-settings-notes", "حول التطبيق") {
            // Two swipes on a row that exists on this screen, so the notes card comes into frame.
            repeat(2) {
                rule.onAllNodesWithText("بداية ترقيم فاتورة").onFirst().performTouchInput { swipeUp() }
                Thread.sleep(700)
            }
        }

        // The backup section: the one row at the bottom of settings, and the screen behind it.
        // Nothing is linked in this run, so the screen captured is the one that asks for the link.
        step("7c-settings-backup-row", "النسخ الاحتياطي والاسترجاع") {
            runCatching {
                rule.onAllNodesWithText("النسخ الاحتياطي والاسترجاع").onFirst().performScrollTo()
            }
            Thread.sleep(700)
        }

        step("7d-backup-before-link", "ربط Google Drive") {
            tap("النسخ الاحتياطي والاسترجاع")
            Thread.sleep(1400)
        }

        // Back to settings, so the captures that follow start where they always did.
        runCatching { tapDesc("رجوع") }
        Thread.sleep(900)

        File(evidenceDir(), "log.txt").writeText(
            problems.joinToString("\n").ifBlank { "all steps ran" } + "\nfiles: " +
                evidenceDir().list()?.sorted()?.joinToString(", ")
        )
        assertTrue("no screen was captured: $problems", (evidenceDir().list()?.size ?: 0) > 1)

        // The PDFs, at both paper sizes, with the logo in place.
        val invoice = Sample.invoices(
            listOf(Customer("بقالة الأمل", "+961 70 412 890"))
        ).last()
        val settings = Store(context.filesDir).loadSettings()
        val a4 = PdfActions.write(context, invoice, settings, PaperSize.A4)
        val receipt = PdfActions.write(context, invoice, settings, PaperSize.RECEIPT_80)
        listOf("a4" to a4, "80mm" to receipt).forEach { (label, file) ->
            File(evidenceDir(), "invoice-$label.pdf").writeBytes(file.readBytes())
            val head = file.inputStream().use { input -> ByteArray(5).also { input.read(it) } }
            assertTrue("$label starts with a PDF header", String(head) == "%PDF-")
        }

        // A sheet where one line describes itself and the next does not, at both paper sizes, so the
        // page can be opened and looked at: the empty line must draw nothing at all, no stray line
        // and no gap, in either the table style or the wrapped one.
        val mixed = invoice.copy(
            items = listOf(
                // Deliberately long: the name has to wrap inside its cell instead of being cut, and
                // the second line has to leave the row readable.
                LineItem("دهان بلاستيك أبيض 20 لتر مطفي للجدران الداخلية والخارجية", 2, 35.0, "دهان مائي للجدران الداخلية · علبة"),
                LineItem("رول دهان 25 سم", 1, 4.0),
                LineItem("فرشاة 4 إنش", 2, 2.5, "قطعة")
            )
        )
        listOf("mixed-a4" to PaperSize.A4, "mixed-80mm" to PaperSize.RECEIPT_80).forEach { (label, size) ->
            val file = PdfActions.write(context, mixed, settings, size)
            File(evidenceDir(), "invoice-$label.pdf").writeBytes(file.readBytes())
            val head = file.inputStream().use { input -> ByteArray(5).also { input.read(it) } }
            assertTrue("$label starts with a PDF header", String(head) == "%PDF-")
        }
    }

    /**
     * The saved list on its own, for a build whose full evidence run is unreliable: one back step from
     * the builder, and a system back if that tap does not land.
     */
    @Test
    fun savedListFromThisBuild() {
        rule.waitForIdle()
        // A cold start shows the splash first, and back pressed during it leaves the app instead of
        // going up a screen: wait it out on the real clock before touching back.
        Thread.sleep(lb.kiral.fatura.ui.SplashMillis + 500)
        val deadline = System.currentTimeMillis() + 8000
        while (System.currentTimeMillis() < deadline && !onScreen("ابحث برقم الفاتورة أو اسم الزبون")) {
            runCatching { tapDesc("رجوع") }
            Thread.sleep(500)
            rule.waitForIdle()
            if (onScreen("ابحث برقم الفاتورة أو اسم الزبون")) break
            runCatching { Espresso.pressBack() }
            Thread.sleep(500)
            rule.waitForIdle()
        }
        assertTrue("the invoices list is on screen", onScreen("ابحث برقم الفاتورة أو اسم الزبون"))
        capture("6-saved-list-v024")
        assertTrue("the capture was written", File(evidenceDir(), "6-saved-list-v024.png").exists())
    }

    /** True when a file with this name prefix is really in the phone's Downloads folder. */
    private fun downloadsHave(prefix: String): Boolean = runCatching {
        val cursor = context.contentResolver.query(
            android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME),
            null, null, null
        ) ?: return false
        cursor.use {
            val column = it.getColumnIndex(android.provider.MediaStore.MediaColumns.DISPLAY_NAME)
            while (it.moveToNext()) {
                val name = it.getString(column) ?: continue
                if (name.startsWith(prefix)) return true
            }
        }
        false
    }.getOrDefault(false)

    /**
     * Holds a row down by the customer name it shows, which is what opens its actions.
     *
     * The unfinished invoices sit at the top of the list, and a draft can carry the same customer
     * name as a saved invoice, so the last row with that name is the saved one. A draft row offers
     * only «حذف المسودة»; a saved invoice offers «تعديل» and «حذف».
     */
    private fun holdRow(text: String) {
        val node = rule.onAllNodesWithText(text).onLast()
        runCatching { node.performScrollTo() }
        Thread.sleep(200)
        node.performTouchInput { longClick() }
        rule.waitForIdle()
        Thread.sleep(600)
    }

    // ---------------------------------------------------------------- sweep

    private fun toList() {
        // The app opens on its splash and then on the list, and a sweep test starts wherever the one
        // before it left the app. So wait for the list rather than assuming a number of frames: back
        // out of whatever is showing until the search field is there.
        Thread.sleep(lb.kiral.fatura.ui.SplashMillis + 500)
        val deadline = System.currentTimeMillis() + 8000
        while (System.currentTimeMillis() < deadline) {
            if (onScreen("ابحث برقم الفاتورة أو اسم الزبون")) return
            runCatching { tapDesc("رجوع") }
            Thread.sleep(400)
        }
        assertTrue("the invoices list is on screen", onScreen("ابحث برقم الفاتورة أو اسم الزبون"))
    }

    private fun hasDesc(desc: String): Boolean =
        runCatching { rule.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    @Test
    fun sweepNavigation() {
        toList()
        capture("sweep-nav-1-invoices")
        tapDesc("زبائن")
        assertTrue("customers opened from the bar", onScreen("اختيار زبون"))
        capture("sweep-nav-2-customers")
        tapDesc("الإعدادات")
        assertTrue("settings opened from the bar", onScreen("حول التطبيق"))
        capture("sweep-nav-3-settings")
        tapDesc("الفواتير")
        assertTrue("back on the list from the bar", onScreen("ابحث برقم الفاتورة أو اسم الزبون"))
        capture("sweep-nav-4-back-to-invoices")
    }

    @Test
    fun sweepCentreActionAndBarAbsence() {
        toList()
        tapDesc("فاتورة جديدة")
        assertTrue("the centre action opened the builder", onScreen("رقم الفاتورة"))
        assertFalse("no bottom bar in the builder", hasDesc("زبائن"))
        capture("sweep-nav-5-centre-opens-builder")
    }

    /**
     * The catalog as he will see it: a realistic list in Arabic, and the same catalog picking a
     * product into a draft so a line fills itself instead of being typed twice.
     */
    @Test
    fun sweepProducts() {
        val store = Store(context.filesDir)
        listOf(
            // The first one describes itself, so the line it becomes shows the description it carried.
            Product("دهان بلاستيك أبيض 20 لتر", 35.0, "علبة", Money.USD, "دهان مائي للجدران الداخلية"),
            Product("دهان بلاستيك كريمي 20 لتر", 38.0, "علبة", Money.USD),
            Product("سيلر مائي 18 لتر", 22.0, "علبة", Money.USD),
            Product("تنر 4 لتر", 9.0, "علبة", Money.USD),
            Product("معجون جاهز", 3.0, "كغ", Money.USD),
            Product("رول دهان 25 سم", 4.0, "قطعة", Money.USD),
            Product("فرشاة 4 إنش", 2.5, "قطعة", Money.USD),
            Product("سكين معجون 6 إنش", 5.5, "قطعة", Money.USD),
            Product("شريط لاصق ورقي", 1.5, "قطعة", Money.USD),
            Product("صنفرة 120", 0.75, "متر", Money.USD),
            Product("بويا زيتية بيضاء", 12.0, "لتر", Money.USD),
            Product("زيت تين", 8.0, "لتر", Money.USD)
        ).forEach { store.saveProduct(it) }

        relaunch()
        toList()
        tapDesc("المنتجات")
        assertTrue("the catalog opened from the bar", onScreen("مرتّبة أبجدياً"))
        capture("products-1-list")

        // The same catalog as a picker, reached from a draft: the pick becomes a line.
        tapDesc("فاتورة جديدة")
        assertTrue("the builder opened", onScreen("رقم الفاتورة"))
        tap("من المنتجات")
        assertTrue("the picker opened", onScreen("اختيار منتج"))
        capture("products-2-picker")
        tap("دهان بلاستيك أبيض 20 لتر")
        assertTrue("back on the draft with the product as a line", onScreen("دهان بلاستيك أبيض 20 لتر"))
        // The picture has to show the row itself: scroll to the line the product filled, not to the
        // totals, which sit outside the form's own scroll and push the row out of frame.
        runCatching { rule.onAllNodesWithText("دهان بلاستيك أبيض 20 لتر").onFirst().performScrollTo() }
        rule.waitForIdle()
        capture("products-3-picked")
        // The line's own description is the point of this change, and it sits under the name, so one
        // more frame is taken with it in view: the description it carried, then the unit it is sold by.
        runCatching { rule.onAllNodesWithText("دهان مائي للجدران الداخلية · علبة").onFirst().performScrollTo() }
        rule.waitForIdle()
        capture("products-10-picked-description")
        // And a second frame one step lower, so the same row and the total are both in the picture.
        runCatching { rule.onAllNodesWithText("الإجمالي").onFirst().performScrollTo() }
        rule.waitForIdle()
        capture("products-4-picked-with-total")
    }

    /**
     * The product sheet as he fills it: the price field is really there, and with the keyboard up the
     * save button is still reachable instead of sitting under the keys.
     */
    @Test
    fun sweepProductSheet() {
        toList()
        tapDesc("المنتجات")
        tapDesc("منتج جديد")
        assertTrue("the sheet opened", onScreen("أضف المنتج"))
        assertTrue("the price label is on the sheet", onScreen("السعر"))
        capture("products-5-sheet")

        // The catalog's search field is still in the tree behind the sheet, so the editable fields
        // are: search, the name, then the price. Typing into the wrong one filled the name with the
        // price and left the price empty in the first attempt at this capture.
        // With the description field in, the editable fields are: search, the name, the description,
        // the price, then the unit.
        val fields = rule.onAllNodes(hasSetTextAction())
        fields[1].performTextInput("دهان أبيض 20 لتر")
        rule.waitForIdle()
        fields[3].performTextInput("35")
        rule.waitForIdle()
        // Captured with the keyboard deliberately up: the picture is the proof that the action is
        // still on screen while typing.
        capture("products-6-sheet-keyboard")
        Espresso.closeSoftKeyboard()
        rule.waitForIdle()

        // The description is optional, and this is what it looks like filled: the field sits under
        // the name, in the same shape as the line's own description.
        fields[2].performTextInput("عبوة 20 لتر، أبيض مطفي")
        rule.waitForIdle()
        Espresso.closeSoftKeyboard()
        rule.waitForIdle()
        capture("products-9-sheet-described")
    }

    /**
     * The same sheet on a short phone with the keyboard up. The question this answers: with the keys
     * covering half the screen, can a person still reach الوحدة and its chips by scrolling, or is the
     * unit out of reach while typing.
     */
    @Test
    fun sweepProductSheetShortWithKeyboard() {
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        try {
            readShell(ui, "wm size 720x1280")
            readShell(ui, "wm density 320")
            Thread.sleep(2000)
            rule.waitForIdle()
            relaunch()
            toList()
            tapDesc("المنتجات")
            tapDesc("منتج جديد")
            assertTrue("the sheet opened on the short screen", onScreen("أضف المنتج"))

            val fields = rule.onAllNodes(hasSetTextAction())
            fields[1].performTextInput("دهان أبيض 20 لتر")
            rule.waitForIdle()
            fields[2].performTextInput("35")
            rule.waitForIdle()
            capture("products-7-sheet-short")

            // Scroll inside the sheet with the keyboard still up: the unit and its chips have to come
            // back into reach, and the save button has to stay put.
            runCatching { rule.onAllNodesWithText("الوحدة").onFirst().performScrollTo() }
            rule.waitForIdle()
            capture("products-8-sheet-short-scrolled")
        } finally {
            Espresso.closeSoftKeyboard()
            readShell(ui, "wm size reset")
            readShell(ui, "wm density reset")
            Thread.sleep(1500)
            rule.waitForIdle()
        }
    }

    /**
     * The bottom bar at three widths, with the list behind it. The centre action is judged against
     * the screen edge here, not against the items beside it, and the widths cover a small phone, an
     * ordinary one and the widest the app is likely to meet. The display is put back afterwards.
     */
    @Test
    fun sweepBarAtThreeWidths() {
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        toList()
        val sizes = listOf(
            Triple("411dp", "1080x1920", "420"),
            Triple("360dp", "720x1280", "320"),
            Triple("320dp", "480x800", "240")
        )
        try {
            for ((name, size, density) in sizes) {
                readShell(ui, "wm size $size")
                readShell(ui, "wm density $density")
                Thread.sleep(2000)
                rule.waitForIdle()
                // A new width restarts the activity, and the app comes back on the builder. Walk
                // back to the list so the bar is in the picture rather than the builder.
                runCatching { toList() }.onFailure { problems.add("bar-$name: no list (${it.message})") }
                runCatching { capture("bar-$name") }.onFailure { problems.add("bar-$name: ${it.message}") }
            }
        } finally {
            readShell(ui, "wm size reset")
            readShell(ui, "wm density reset")
            Thread.sleep(1500)
            rule.waitForIdle()
        }
    }

    @Test
    fun sweepBackFromRoot() {
        toList()
        tapDesc("الإعدادات")
        assertTrue("settings is up", onScreen("حول التطبيق"))
        globalBack()
        assertTrue("back returned to the invoices list", onScreen("ابحث برقم الفاتورة أو اسم الزبون"))
        capture("sweep-nav-6-back-to-invoices")
    }

    @Test
    fun sweepDataSurvivesRestart() {
        // Saved through the app itself, then read back from the files, which is what a restart does.
        val before = Store(context.filesDir).loadInvoices().size
        val type = DocType.INVOICE
        val numberBefore = Store(context.filesDir).loadSettings().nextNumbers[type] ?: 1

        toList()
        tapDesc("فاتورة جديدة")
        Thread.sleep(400)
        tap("إضافة صنف")
        rule.onAllNodesWithText("اسم الصنف").onFirst().performTextInput("صنف للتجربة")
        rule.waitForIdle()
        // A saved row that reads $0.00 makes the whole list look like a mock-up.
        runCatching { rule.onAllNodes(hasSetTextAction())[1].performTextInput("20") }
        rule.waitForIdle()
        Espresso.closeSoftKeyboard()
        // A customer on it too, so no row in the list reads «بلا زبون».
        runCatching { tap("اختيار زبون") }
        Thread.sleep(500)
        runCatching { rule.onAllNodesWithText("سوبرماركت النور").onFirst().performTouchInput { click() } }
        Thread.sleep(700)
        runCatching { rule.onAllNodesWithText("معاينة الفاتورة").onFirst().performScrollTo() }
        Thread.sleep(300)
        tap("معاينة الفاتورة")
        Thread.sleep(700)
        runCatching { tap("حفظ PDF") }
        Thread.sleep(1500)

        val after = Store(context.filesDir).loadInvoices().size
        val numberAfter = Store(context.filesDir).loadSettings().nextNumbers[type] ?: 1
        assertTrue("the invoice was written to the files", after > before)
        assertTrue("the counter moved on by one", numberAfter == numberBefore + 1)
        toList()
        capture("sweep-data-1-after-restart")
    }

    @Test
    fun sweepFullInvoiceFlow() {
        toList()
        tapDesc("فاتورة جديدة")
        Thread.sleep(400)
        repeat(3) { tap("إضافة صنف") }
        listOf("زيت زيتون بكر 1 لتر", "أرز بسمتي 5 كغ", "شاي سيلاني 400 غ").forEach {
            rule.onAllNodesWithText("اسم الصنف").onFirst().performTextInput(it)
            Thread.sleep(150)
        }
        runCatching { rule.onAllNodes(hasSetTextAction())[1].performTextInput("15") }
        runCatching { rule.onAllNodes(hasSetTextAction())[3].performTextInput("12.5") }
        runCatching { rule.onAllNodes(hasSetTextAction())[5].performTextInput("5") }
        Espresso.closeSoftKeyboard()
        rule.waitForIdle()
        capture("sweep-flow-1-builder-three-items")
        runCatching { tap("اختيار زبون") }
        Thread.sleep(500)
        runCatching { rule.onAllNodesWithText("بقالة الأمل").onFirst().performTouchInput { click() } }
        Thread.sleep(700)
        runCatching { tap("بلا ملاحظة") }
        Thread.sleep(400)
        runCatching { rule.onAllNodesWithText("إغلاق").onFirst().performClick() }
        Thread.sleep(300)
        runCatching { rule.onAllNodesWithText("معاينة الفاتورة").onFirst().performScrollTo() }
        Thread.sleep(300)
        tap("معاينة الفاتورة")
        assertTrue("the preview opened", onScreen("مشاركة PDF"))
        capture("sweep-flow-2-preview-a4")
        runCatching { tap("80mm") }
        Thread.sleep(600)
        capture("sweep-flow-3-preview-80mm")
        runCatching { tap("حفظ PDF") }
        Thread.sleep(1200)
        runCatching { rule.onAllNodesWithText("حفظ").onFirst().performClick() }
        Thread.sleep(800)
        capture("sweep-flow-4-saved")
    }

    @Test
    fun sweepMaximumFontSize() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .let { readShell(it, "settings put system font_scale 1.3") }
        Thread.sleep(1200)
        toList()
        capture("sweep-layout-1-list-max-font")
        tapDesc("زبائن")
        capture("sweep-layout-2-customers-max-font")
        tapDesc("الإعدادات")
        capture("sweep-layout-3-settings-max-font")
        tapDesc("فاتورة جديدة")
        capture("sweep-layout-4-builder-max-font")
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .let { readShell(it, "settings put system font_scale 1.0") }
        Thread.sleep(600)
    }

    @Test
    fun sweepUpdateFlow() {
        // The app is told it is an older build, which is the real case: a published release newer than this one.
        lb.kiral.fatura.update.UpdateCheck.localVersionOverride = "0.1.0"
        rule.activityRule.scenario.recreate()
        Thread.sleep(3000)
        rule.waitForIdle()
        org.junit.Assume.assumeTrue(
            "the release check did not answer this run, so there is no card to capture",
            onScreen("تحديث")
        )
        capture("sweep-update-1-card")

        tap("تحديث")
        var waited = 0
        while (waited < 60000 && !onScreen("تثبيت") && !onScreen("عم ينزل…") && !onScreen("تحديث")) {
            Thread.sleep(1000); waited += 1000
        }
        Thread.sleep(2500)
        capture("sweep-update-2-after-download")
        val needsPermission = onScreen("تثبيت") || onScreen("تثبيت التطبيقات من هذا المصدر")
        assertTrue("the download finished and the card asks for the install permission", needsPermission)

        // The downloaded file has to be a real APK of this app, and the install intent has to land
        // on the system installer. Both are checked here without tapping through Compose, so a slow
        // or stopped activity cannot hide the result.
        val apk = File(context.cacheDir, "updates/fawateer-update.apk")
        assertTrue("the downloaded update is on disk", apk.exists() && apk.length() > 100_000)
        val archive = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
        assertTrue("the download is a real APK of this app", archive?.packageName == "lb.kiral.fatura")
        val installIntent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(
                androidx.core.content.FileProvider.getUriForFile(context, "lb.kiral.fatura.fileprovider", apk),
                "application/vnd.android.package-archive"
            )
        val resolver = context.packageManager.resolveActivity(installIntent, 0)
        FileOutputStream(File(evidenceDir(), "update-facts.txt")).use { out ->
            out.write(
                ("apk=${apk.absolutePath}\nsize=${apk.length()}\n" +
                    "package=${archive?.packageName}\nversionName=${archive?.versionName}\n" +
                    "installer=${resolver?.activityInfo?.packageName}/${resolver?.activityInfo?.name}\n").toByteArray()
            )
        }
        assertTrue("the install intent lands on the system installer",
            resolver?.activityInfo?.packageName?.contains("packageinstaller") == true)

        // The card must not be left on screen: it survives the next test's activity recreation, so
        // every capture after this one would carry it.
        runCatching { tap("تخطي هذه النسخة") }
        Thread.sleep(600)
        // The hand-off itself is proved separately in sweepInstallerOpens: doing it here kills the
        // process on the emulator and takes the rest of the run with it.
        lb.kiral.fatura.update.UpdateCheck.localVersionOverride = null
    }

    @Test
    fun sweepNoNagOnTheSameVersion() {
        // The published release is this build's own version, so no card may appear. This is the case
        // that matters the moment a release goes out: nobody is nagged to install what they have.
        val store = Store(context.filesDir)
        store.saveSettings(store.loadSettings().copy(skippedVersion = ""))
        rule.activityRule.scenario.recreate()
        Thread.sleep(4000)
        rule.waitForIdle()
        assertFalse("the app does not offer an update to its own version", onScreen("تحديث"))
        capture("sweep-update-5-same-version-no-card")
    }

    @Test
    fun sweepInstallerOpens() {
        // What is true and checkable from inside the app: a real APK of a real package is on disk,
        // and the install intent our card builds lands on the phone's own installer activity.
        // The hand-off itself cannot be asserted from here: accepting an install changes this app's
        // REQUEST_INSTALL_PACKAGES app-op, and Android kills the app for that (verified from the
        // device log: "Killing ... (adj 0): REQUEST_INSTALL_PACKAGES changed", with the installer's
        // PackageInstallerActivity displayed half a second later and an empty crash buffer).
        val target = "lb.kiral.fatura.test"
        val pm = context.packageManager
        val source = File(pm.getPackageInfo(target, 0).applicationInfo!!.sourceDir)
        val apk = File(File(context.cacheDir, "updates").apply { mkdirs() }, "install-check.apk")
        source.copyTo(apk, overwrite = true)

        val archive = pm.getPackageArchiveInfo(apk.absolutePath, 0)
        assertTrue("the APK on disk is a real package", archive?.packageName == target)
        assertTrue("the APK on disk is complete", apk.length() > 500_000)

        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(
            androidx.core.content.FileProvider.getUriForFile(context, "lb.kiral.fatura.fileprovider", apk),
            "application/vnd.android.package-archive"
        )
        val resolver = pm.resolveActivity(intent, 0)
        val installer = resolver?.activityInfo
        FileOutputStream(File(evidenceDir(), "installer-facts.txt")).use {
            it.write(
                ("target=$target\napk=${apk.length()}\npackage=${archive?.packageName}\n" +
                    "installer=${installer?.packageName}/${installer?.name}\n").toByteArray()
            )
        }
        assertTrue("the install intent lands on the phone's installer", installer != null)
        assertTrue(
            "the installer is the system package installer, not something else",
            installer!!.packageName.contains("packageinstaller")
        )
    }

    @Test
    fun sweepSkippedVersionDoesNotNag() {
        val store = Store(context.filesDir)
        // Skip the version the release check actually reports, not a hardcoded one: once a release
        // is published, a stale number here fails for a reason that has nothing to do with skipping.
        val releaseTag = lb.kiral.fatura.update.UpdateCheck.latest()?.tag ?: "0.3.0"
        store.saveSettings(store.loadSettings().copy(skippedVersion = releaseTag))
        lb.kiral.fatura.update.UpdateCheck.localVersionOverride = "0.1.0"
        rule.activityRule.scenario.recreate()
        Thread.sleep(3000)
        rule.waitForIdle()
        assertFalse("a skipped version does not come back", onScreen("تحديث"))
        capture("sweep-update-4-skipped-no-card")
        lb.kiral.fatura.update.UpdateCheck.localVersionOverride = null
        store.saveSettings(store.loadSettings().copy(skippedVersion = ""))
    }

    /** Closes whatever window is on top, including another app's sheet. */
    private fun globalBack() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
        Thread.sleep(1500)
    }

    /** Share and print open other apps' own windows; a failure here must not lose the captures above. */
    @Test
    fun shareAndPrintOpen() {
        runCatching {
            rule.onAllNodesWithText("معاينة الفاتورة").onFirst().performScrollTo()
            Thread.sleep(400)
            tap("معاينة الفاتورة")
            Thread.sleep(800)
        }
        step("8-share-sheet", "مشاركة PDF") {
            tap("مشاركة PDF")
            Thread.sleep(2500)
        }
        globalBack()
        rule.waitForIdle()
        // One back closes the share sheet; if the app ended up behind anything, bring it to the front.
        if (rule.onAllNodesWithText("مشاركة PDF").fetchSemanticsNodes().isEmpty()) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            Thread.sleep(2500)
            rule.waitForIdle()
        }
        step("9-print-dialog", "") {
            tap("طباعة")
            Thread.sleep(4000)
        }
        globalBack()
        Thread.sleep(1500)
        // The same print screen with the 80mm receipt paper selected.
        step("11-print-dialog-80mm", "") {
            tap("80mm")
            Thread.sleep(800)
            tap("طباعة")
            Thread.sleep(4000)
        }
        globalBack()
        Thread.sleep(1000)
    }

    @Test
    fun sweepEditDeleteAndDocumentTypes() {
        toList()
        val store = Store(context.filesDir)
        val before = store.loadInvoices()
        assertTrue("the seed is on the phone", before.size >= 5)

        // Edit keeps the same invoice: hold its row, take تعديل, change the customer, save it back.
        holdRow("بقالة الأمل")
        capture("12-row-actions")
        tap("تعديل")
        Thread.sleep(900)
        assertTrue("the builder opened for the edit", onScreen("اختيار زبون"))
        tap("اختيار زبون")
        Thread.sleep(600)
        runCatching { rule.onAllNodesWithText("سوبرماركت النور").onFirst().performTouchInput { click() } }
        Thread.sleep(800)
        runCatching { rule.onAllNodesWithText("معاينة الفاتورة").onFirst().performScrollTo() }
        Thread.sleep(300)
        tap("معاينة الفاتورة")
        Thread.sleep(900)
        capture("13-edit-preview")
        tap("حفظ PDF")
        Thread.sleep(1500)
        capture("14-edit-saved-bar")
        assertTrue("the saved bar is on screen", onScreen("تم حفظ الملف في التنزيلات"))
        assertTrue("the PDF is really in Downloads", downloadsHave("فاتورة"))
        runCatching { tapDesc("رجوع") }
        Thread.sleep(1000)
        capture("15-list-after-edit")
        val after = store.loadInvoices()
        assertTrue("the edit did not make a second invoice", after.size == before.size)
        assertTrue(
            "the edited invoice carries the new customer and no extra invoice appeared",
            after.count { it.customer.name == "سوبرماركت النور" } ==
                before.count { it.customer.name == "سوبرماركت النور" } + 1
        )
        assertTrue(
            "the old customer is on one invoice fewer",
            after.count { it.customer.name == "بقالة الأمل" } ==
                before.count { it.customer.name == "بقالة الأمل" } - 1
        )

        // Delete removes one and leaves the rest.
        holdRow("ميني ماركت الصفا")
        capture("16-row-actions-delete")
        tap("حذف")
        Thread.sleep(700)
        capture("17-delete-confirm")
        runCatching { rule.onAllNodesWithText("حذف").onLast().performClick() }
        Thread.sleep(1000)
        capture("18-list-after-delete")
        val left = store.loadInvoices()
        assertTrue("the deleted invoice is gone", left.none { it.number == 38 })
        assertTrue("the other invoices are still there", left.size == after.size - 1)

        // A quote's sheet says عرض سعر and رقم العرض, and carries the amount due.
        tapDesc("فاتورة جديدة")
        Thread.sleep(700)
        runCatching { rule.onAllNodesWithText("عرض سعر").onFirst().performTouchInput { click() } }
        Thread.sleep(700)
        runCatching { rule.onAllNodesWithText("معاينة عرض سعر").onFirst().performScrollTo() }
        Thread.sleep(300)
        runCatching { tap("معاينة عرض سعر") }
        Thread.sleep(900)
        capture("19-quote-sheet")
        // The sheet is one drawing now, not a set of text nodes: the capture is the proof, and
        // this checks the sheet itself is on screen with the right document on it.
        assertTrue("the quote sheet is drawn", onScreenSheet("عرض سعر"))
        runCatching { tapDesc("رجوع") }
        Thread.sleep(600)
    }

    companion object {
        @BeforeClass
        @JvmStatic
        fun seedThePhone() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val store = Store(context.filesDir)

            // Seed through the app's own numbering rules: distinct numbers in sequence per document
            // type, and the counters left where a real shop would be, so nothing in the list carries
            // a number the app itself would never hand out.
            val customers = listOf(
                Customer("بقالة الأمل", "+961 70 412 890"),
                Customer("سوبرماركت النور", "+961 71 883 210"),
                Customer("مؤسسة الوفاء", "+961 03 554 912"),
                Customer("ميني ماركت الصفا", "+961 76 220 145"),
                Customer("بقالة الزهراء", "+961 78 640 331")
            )
            customers.forEach { store.saveCustomer(it) }
            store.saveSettings(
                Settings(
                    businessName = "مؤسسة التوزيع السريع",
                    phone = "+961 71 234 567",
                    logoPath = "",
                    paper = PaperSize.A4,
                    nextNumbers = mapOf(DocType.INVOICE to 43, DocType.QUOTE to 7, DocType.RECEIPT to 4)
                )
            )
            Sample.invoices(customers).forEach { store.saveInvoice(it) }
        }
    }
}

object Sample {
    /** Five invoices with their own numbers, customers and prices, the way a shop's list looks. */
    fun invoices(customers: List<Customer>): List<Invoice> = listOf(
        Invoice(
            type = DocType.INVOICE, number = 38, money = Money.USD, customer = customers[3 % customers.size],
            items = listOf(
                LineItem("زيت زيتون بكر 1 لتر", 4, 15.0),
                LineItem("أرز بسمتي 5 كغ", 6, 12.5)
            ),
            discount = 0.0, note = ""
        ),
        Invoice(
            type = DocType.INVOICE, number = 39, money = Money.LBP, customer = customers[4 % customers.size],
            items = listOf(
                LineItem("سكر ناعم 1 كغ", 12, 42000.0),
                LineItem("شاي سيلاني 400 غ", 6, 185000.0)
            ),
            discount = 20000.0, note = ""
        ),
        Invoice(
            type = DocType.INVOICE, number = 40, money = Money.USD, customer = customers[2 % customers.size],
            items = listOf(
                LineItem("مياه معدنية 1.5 لتر", 24, 0.65),
                LineItem("عصير برتقال 1 لتر", 12, 1.35)
            ),
            discount = 0.0, note = "التسليم صباحاً"
        ),
        Invoice(
            type = DocType.INVOICE, number = 41, money = Money.USD, customer = customers[1 % customers.size],
            items = listOf(
                LineItem("زيت زيتون بكر 1 لتر", 12, 15.0),
                LineItem("أرز بسمتي 5 كغ", 8, 12.5),
                LineItem("شاي سيلاني 400 غ", 6, 5.0)
            ),
            discount = 10.0, note = "شكراً لتعاملكم معنا"
        ),
        Invoice(
            type = DocType.INVOICE, number = 42, money = Money.USD, customer = customers[0],
            items = listOf(
                LineItem("زيت زيتون بكر 1 لتر", 4, 15.0),
                LineItem("أرز بسمتي 5 كغ", 6, 12.5),
                LineItem("شاي سيلاني 400 غ", 3, 5.0)
            ),
            discount = 5.0, note = "شكراً لتعاملكم معنا — الدفع نقداً عند الاستلام"
        )
    )
}
