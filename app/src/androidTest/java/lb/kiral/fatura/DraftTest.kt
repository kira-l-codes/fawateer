package lb.kiral.fatura

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import lb.kiral.fatura.data.Store
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The invoice in progress, on a real filesystem.
 *
 * What these hold to: a draft is never a document, so it carries no number; a second unfinished
 * invoice joins the first instead of replacing it; and saving a draft takes its number from the
 * running count at that moment, never from the draft.
 */
@RunWith(AndroidJUnit4::class)
class DraftTest {

    private lateinit var dir: File

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        dir = File(context.cacheDir, "drafts-${System.nanoTime()}")
        dir.mkdirs()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun unfinished(customer: String, price: Double = 12.5): Invoice = Invoice(
        customer = Customer(customer, ""),
        items = listOf(LineItem(name = "زيت زيتون", qty = 1, unitPrice = price))
    )

    @Test
    fun aDraftComesBackAsItWasWritten() {
        val store = Store(dir)

        val saved = store.saveDraft(unfinished("بقالة الأمل"))

        assertNotNull("a draft that was written must say so", saved)
        val back = store.loadDrafts()
        assertEquals(1, back.size)
        assertEquals("بقالة الأمل", back[0].customer.name)
        assertEquals(12.5, back[0].items[0].unitPrice, 0.0001)
        assertEquals("the id is kept so the next write updates the same draft", saved!!.id, back[0].id)
    }

    @Test
    fun aDraftHoldsNoNumber() {
        val store = Store(dir)

        // The form shows the next number, and the draft is written with that number on it.
        store.saveDraft(unfinished("بقالة الأمل").copy(number = 7))

        assertEquals("a draft must never claim a number", 0, store.loadDrafts()[0].number)
        assertEquals("the running count is untouched", 1, store.nextNumber(DocType.INVOICE, store.loadSettings()))
    }

    @Test
    fun aSecondUnfinishedInvoiceJoinsTheFirst() {
        val store = Store(dir)

        store.saveDraft(unfinished("بقالة الأمل"))
        store.saveDraft(unfinished("بقالة الزهراء"))

        val all = store.loadDrafts()
        assertEquals("the new one must not replace the old one", 2, all.size)
        assertEquals(setOf("بقالة الأمل", "بقالة الزهراء"), all.map { it.customer.name }.toSet())
    }

    @Test
    fun writingTheSameDraftAgainUpdatesItInsteadOfAddingACopy() {
        val store = Store(dir)
        val first = store.saveDraft(unfinished("بقالة الأمل"))!!

        store.saveDraft(first.copy(customer = Customer("بقالة الأمل", "70123456")))

        val all = store.loadDrafts()
        assertEquals(1, all.size)
        assertEquals("70123456", all[0].customer.phone)
    }

    @Test
    fun savingOneDraftTakesTheNextNumberAndClearsIt() {
        val store = Store(dir)
        val settings = store.loadSettings()
        val draft = store.saveDraft(unfinished("بقالة الأمل").copy(number = 3))!!

        // What the app does on «حفظ»: the number is asked for at that moment, then the draft goes.
        val numbered = draft.copy(number = store.nextNumber(DocType.INVOICE, settings))
        assertNotNull("the draft became a real invoice", store.saveInvoice(numbered))
        assertTrue(store.deleteDraft(draft.id))

        assertEquals(1, store.loadInvoices().size)
        assertEquals(1, store.loadInvoices()[0].number)
        assertTrue("a saved invoice must not leave its draft behind", store.loadDrafts().isEmpty())
    }

    @Test
    fun twoDraftsSavedOneAfterTheOtherNeverShareANumber() {
        val store = Store(dir)
        // Both unfinished invoices were opened while the count stood at 1, so both read 0001.
        val first = store.saveDraft(unfinished("بقالة الأمل").copy(number = 1))!!
        val second = store.saveDraft(unfinished("بقالة الزهراء").copy(number = 1))!!

        var settings = store.loadSettings()
        val one = first.copy(number = store.nextNumber(DocType.INVOICE, settings))
        assertNotNull("the first draft was saved", store.saveInvoice(one))
        settings = settings.copy(nextNumbers = settings.nextNumbers + (DocType.INVOICE to one.number + 1))

        val two = second.copy(number = store.nextNumber(DocType.INVOICE, settings))
        assertNotNull("the second draft was saved", store.saveInvoice(two))

        val numbers = store.loadInvoices().map { it.number }.sorted()
        assertEquals("the second invoice must not repeat the first one's number", listOf(1, 2), numbers)
    }

    @Test
    fun theDraftsFileCarriesTheFormatMarkerAndIsRefusedFromANewerVersion() {
        val store = Store(dir)
        store.saveDraft(unfinished("بقالة الأمل"))
        val written = JSONObject(File(dir, "drafts.json").readText())
        assertEquals("the drafts file is a data file like the others", 1, written.getInt("format"))

        File(dir, "drafts.json").writeText("""{"format":2,"items":[]}""")
        val afterUpgrade = Store(dir)

        assertTrue(afterUpgrade.loadDrafts().isEmpty())
        assertTrue("a newer drafts file is left alone, not written over", afterUpgrade.newerFiles().contains("drafts.json"))
    }
}
