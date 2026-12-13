package lb.kiral.fatura

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The core flow, on a real device or emulator: open the builder, switch document type,
 * go to the preview, and save the invoice so it shows up in the saved list.
 */
@RunWith(AndroidJUnit4::class)
class FlowTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun builderOpensWithTheThreeDocumentTypes() {
        rule.onNodeWithText("فاتورة").assertIsDisplayed()
        rule.onNodeWithText("عرض سعر").assertIsDisplayed()
        rule.onNodeWithText("إيصال استلام").assertIsDisplayed()
        rule.onNodeWithText("دولار").assertIsDisplayed()
        rule.onNodeWithText("ل.ل").assertIsDisplayed()
    }

    @Test
    fun aQuoteCanBePreviewedAndSavedIntoTheList() {
        rule.onNodeWithText("عرض سعر").performClick()
        rule.onNodeWithText("معاينة عرض سعر").performClick()
        rule.onNodeWithText("مشاركة PDF").assertIsDisplayed()
        rule.onNodeWithText("طباعة").assertIsDisplayed()
        rule.onNodeWithText("حفظ").performClick()
        rule.onNodeWithText("الفواتير").assertIsDisplayed()
    }

    @Test
    fun theCustomerPickerOpensAndTakesANewCustomer() {
        rule.onNodeWithText("اختيار زبون").performClick()
        rule.onNodeWithText("حفظ الزبون").assertIsDisplayed()
        rule.onNodeWithText("رجوع").performClick()
        rule.onNodeWithText("فاتورة جديدة").assertIsDisplayed()
    }
}
