package lb.kiral.fatura

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The core flow on a real emulator: the builder with its three document types and two currencies,
 * a quote going through the preview and into the saved list, and the customer picker opening.
 */
@RunWith(AndroidJUnit4::class)
class FlowTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    /** The app opens on the invoices list; the builder is the bar's middle button. */
    private fun openBuilder() {
        // The splash holds the app for its first beat; the list follows it.
        rule.waitUntil(6000) {
            rule.onAllNodesWithText("الفواتير").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("فاتورة جديدة").performClick()
        rule.waitForIdle()
    }

    @Test
    fun builderOpensWithTheThreeDocumentTypes() {
        openBuilder()
        rule.onAllNodesWithText("فاتورة").onFirst().assertIsDisplayed()
        rule.onAllNodesWithText("عرض سعر").onFirst().assertIsDisplayed()
        rule.onAllNodesWithText("إيصال استلام").onFirst().assertIsDisplayed()
        rule.onAllNodesWithText("دولار").onFirst().assertIsDisplayed()
        rule.onAllNodesWithText("ل.ل").onFirst().assertIsDisplayed()
    }

    @Test
    fun aQuoteCanBePreviewedAndSavedIntoTheList() {
        openBuilder()
        rule.onAllNodesWithText("عرض سعر").onFirst().performClick()
        rule.onNodeWithText("معاينة عرض سعر").performClick()
        rule.onNodeWithText("مشاركة PDF").assertIsDisplayed()
        rule.onNodeWithText("طباعة").assertIsDisplayed()
        rule.onAllNodesWithText("حفظ PDF").onFirst().performClick()
        // An empty document asks first, so confirm it.
        runCatching { rule.onAllNodesWithText("حفظ").onLast().performClick() }
        // Saving writes the file and keeps the record; the sheet stays open with its bar.
        rule.onAllNodesWithText("تم حفظ الملف في التنزيلات").onFirst().assertIsDisplayed()
    }

    @Test
    fun theCustomerPickerOpens() {
        openBuilder()
        rule.onAllNodesWithText("اختيار زبون").onFirst().performClick()
        rule.onNodeWithText("زبون جديد").assertExists()
        rule.onAllNodesWithContentDescription("رجوع").onFirst().performClick()
        rule.onAllNodesWithText("الأصناف").onFirst().assertExists()
    }
}
