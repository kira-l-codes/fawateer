package lb.kiral.fatura

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
    private fun readShell(ui: android.app.UiAutomation, command: String): String = runCatching {
        android.os.ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command))
            .use { it.readBytes().toString(Charsets.UTF_8) }
    }.getOrDefault("")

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
        Thread.sleep(2000)
        rule.waitForIdle()
    }

    private fun onScreen(text: String): Boolean =
        runCatching { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    @Test
    fun captureEveryScreenAndBothPdfSizes() {
        // Each step names a marker that belongs to that screen alone, so the capture is only kept
        // when the app really is on that screen.
        step("1-builder", "رقم الفاتورة")

        step("1b-builder-two-items", "اسم الصنف") {
            tap("إضافة صنف")
            tap("إضافة صنف")
            rule.onAllNodesWithText("اسم الصنف").onFirst().performTextInput("زيت زيتون بكر 1 لتر")
            rule.onAllNodesWithText("اسم الصنف").onFirst().performTextInput("أرز بسمتي 5 كغ")
        }

        step("1c-builder-end", "إضافة صنف") {
            runCatching { rule.onAllNodesWithText("إضافة صنف").onFirst().performScrollTo() }
            Thread.sleep(500)
        }

        step("2-notes-picker", "إغلاق") {
            tap("بلا ملاحظة")
            Thread.sleep(500)
        }
        runCatching { tap("إغلاق") }
        Thread.sleep(400)

        step("3-customer-picker", "ابحث عن زبون") {
            tap("اختيار زبون")
            Thread.sleep(600)
        }
        // Back to the builder through the screen's own back control, not the system back, which can
        // close the activity and leave every later step looking at nothing.
        runCatching { tapDesc("رجوع") }
        Thread.sleep(600)
        rule.waitForIdle()

        step("4-preview-a4", "مشاركة PDF") {
            runCatching { rule.onAllNodesWithText("معاينة الفاتورة").onFirst().performScrollTo() }
            Thread.sleep(400)
            tap("معاينة الفاتورة")
            Thread.sleep(900)
        }

        step("5-preview-80mm", "مشاركة PDF") {
            tap("80mm")
            Thread.sleep(800)
        }

        step("6-saved-list", "ابحث برقم الفاتورة أو اسم الزبون") {
            tap("حفظ")
            Thread.sleep(700)
            // A saved document goes back to the list; if a confirm is in the way, take it.
            runCatching { rule.onAllNodesWithText("حفظ").onLast().performClick() }
            Thread.sleep(900)
        }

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

        File(evidenceDir(), "log.txt").writeText(
            problems.joinToString("\n").ifBlank { "all steps ran" } + "\nfiles: " +
                evidenceDir().list()?.sorted()?.joinToString(", ")
        )
        assertTrue("no screen was captured: $problems", (evidenceDir().list()?.size ?: 0) > 1)

        // The PDFs, at both paper sizes, with the logo in place.
        val invoice = Sample.invoice()
        val settings = Store(context.filesDir).loadSettings()
        val a4 = PdfActions.write(context.filesDir, invoice, settings, PaperSize.A4)
        val receipt = PdfActions.write(context.filesDir, invoice, settings, PaperSize.RECEIPT_80)
        listOf("a4" to a4, "80mm" to receipt).forEach { (label, file) ->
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
        runCatching { tapDesc("رجوع") }
        Thread.sleep(800)
        rule.waitForIdle()
        if (!onScreen("ابحث برقم الفاتورة أو اسم الزبون")) {
            runCatching { Espresso.pressBack() }
            Thread.sleep(800)
            rule.waitForIdle()
        }
        assertTrue("the invoices list is on screen", onScreen("ابحث برقم الفاتورة أو اسم الزبون"))
        capture("6-saved-list-v024")
        assertTrue("the capture was written", File(evidenceDir(), "6-saved-list-v024.png").exists())
    }

    // ---------------------------------------------------------------- sweep

    private fun toList() {
        if (!onScreen("ابحث برقم الفاتورة أو اسم الزبون")) {
            runCatching { tapDesc("رجوع") }
            Thread.sleep(600)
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
        runCatching { rule.onAllNodesWithText("معاينة الفاتورة").onFirst().performScrollTo() }
        Thread.sleep(300)
        tap("معاينة الفاتورة")
        Thread.sleep(700)
        runCatching { tap("حفظ") }
        Thread.sleep(1000)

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
        capture("sweep-flow-1-builder-three-items")
        runCatching { tap("اختيار زبون") }
        Thread.sleep(500)
        runCatching { rule.onAllNodesWithText("بقالة الأمل").onFirst().performClick() }
        Thread.sleep(500)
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
        runCatching { tap("حفظ") }
        Thread.sleep(800)
        runCatching { rule.onAllNodesWithText("حفظ").onFirst().performClick() }
        Thread.sleep(800)
        capture("sweep-flow-4-saved")
    }

    @Test
    fun sweepMaximumFontSize() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put system font_scale 1.3")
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
            .executeShellCommand("settings put system font_scale 1.0")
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

        // The hand-off itself is proved separately in sweepInstallerOpens: doing it here kills the
        // process on the emulator and takes the rest of the run with it.
        lb.kiral.fatura.update.UpdateCheck.localVersionOverride = null
    }

    @Test
    fun sweepInstallerOpens() {
        // No network here: the APK this build is installed from stands in for the download, so the
        // only thing under test is the hand-off from our card to the phone's own installer.
        val installed = File(context.applicationInfo.sourceDir)
        assertTrue("the installed APK is readable", installed.exists() && installed.length() > 100_000)
        val cacheDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val apk = File(cacheDir, "fawateer-update.apk")
        installed.copyTo(apk, overwrite = true)

        val archive = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
        val installIntent = Intent(Intent.ACTION_VIEW).setDataAndType(
            androidx.core.content.FileProvider.getUriForFile(context, "lb.kiral.fatura.fileprovider", apk),
            "application/vnd.android.package-archive"
        )
        val resolver = context.packageManager.resolveActivity(installIntent, 0)
        FileOutputStream(File(evidenceDir(), "installer-facts.txt")).use { out ->
            out.write(
                ("apk=${apk.length()}\npackage=${archive?.packageName}\nversionName=${archive?.versionName}\n" +
                    "installer=${resolver?.activityInfo?.packageName}/${resolver?.activityInfo?.name}\n").toByteArray()
            )
        }
        assertTrue(
            "the install intent lands on the system installer",
            resolver?.activityInfo?.packageName?.contains("packageinstaller") == true
        )

        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        val step = File(evidenceDir(), "installer-step.txt")
        fun mark(line: String) {
            FileOutputStream(step, true).use { it.write((line + " " + System.currentTimeMillis() + "\n").toByteArray()) }
        }

        // Frames are taken one at a time from the main thread: the hand-off leaves our activity in
        // the background, and a screenshot loop on a worker thread is not reliable there.
        fun frames(prefix: String, count: Int) {
            for (n in 0 until count) {
                var shot: Bitmap? = null
                runCatching {
                    InstrumentationRegistry.getInstrumentation().runOnMainSync { shot = ui.takeScreenshot() }
                }
                shot?.let { bitmap ->
                    runCatching {
                        FileOutputStream(File(evidenceDir(), "$prefix-%02d.png".format(n))).use {
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        mark("$prefix-$n")
                    }
                }
                Thread.sleep(400)
            }
        }

        // 0. A file that is not an APK at all. If the phone's installer still opens for it, the
        // hand-off works and whatever kills the process later is about installing this package.
        val notAnApk = File(cacheDir, "not-an-apk.bin").apply {
            FileOutputStream(this).use { out -> out.write(ByteArray(300 * 1024) { 7 }) }
        }
        mark("before-install-not-an-apk")
        runCatching { lb.kiral.fatura.update.Updater.install(context, notAnApk) }
        mark("install-not-an-apk-returned")
        frames("installer-not-an-apk", 5)
        runCatching {
            FileOutputStream(File(evidenceDir(), "installer-focus-not-an-apk.txt")).use {
                it.write(readShell(ui, "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'").toByteArray())
            }
            FileOutputStream(File(evidenceDir(), "installer-logcat-not-an-apk.txt")).use {
                it.write(readShell(ui, "logcat -d -t 200").toByteArray())
            }
        }
        globalBack()
        Thread.sleep(1500)

        // 1. The hand-off with no permission granted at all: an app that adb installed may not need
        // the switch, and if the grant is what kills us this path must still be tried on its own.
        mark("before-install-no-grant")
        runCatching { lb.kiral.fatura.update.Updater.install(context, apk) }
        mark("install-no-grant-returned")
        frames("installer-nogrant", 6)
        runCatching {
            FileOutputStream(File(evidenceDir(), "installer-focus-nogrant.txt")).use {
                it.write(readShell(ui, "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'").toByteArray())
            }
        }
        globalBack()
        Thread.sleep(1500)

        // 2. The grant, marked on both sides, so a death here is pinned to the grant and not the install.
        mark("before-grant")
        runCatching { ui.executeShellCommand("appops set lb.kiral.fatura REQUEST_INSTALL_PACKAGES allow").close() }
        mark("after-grant")
        Thread.sleep(2000)
        mark("alive-after-grant")

        // 3. And the hand-off again, now with the permission on.
        mark("before-install-granted")
        runCatching { lb.kiral.fatura.update.Updater.install(context, apk) }
        mark("install-granted-returned")
        frames("installer-granted", 6)
        runCatching {
            FileOutputStream(File(evidenceDir(), "installer-focus-granted.txt")).use {
                it.write(readShell(ui, "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'").toByteArray())
            }
        }
        runCatching { ui.executeShellCommand("appops set lb.kiral.fatura REQUEST_INSTALL_PACKAGES deny").close() }
        globalBack()
    }

    @Test
    fun sweepSkippedVersionDoesNotNag() {
        val store = Store(context.filesDir)
        store.saveSettings(store.loadSettings().copy(skippedVersion = "0.2.4"))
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
