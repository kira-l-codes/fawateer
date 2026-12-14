package lb.kiral.fatura

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import lb.kiral.fatura.data.Store
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The write path, on a real device filesystem.
 *
 * These live in androidTest and not in the JVM tests because they go through `org.json` and a real
 * disk, and because the point of them is what survives on the disk after a write — a JVM stub would
 * test nothing.
 */
@RunWith(AndroidJUnit4::class)
class StoreWriteTest {

    private lateinit var dir: File

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        dir = File(context.cacheDir, "store-write-${System.nanoTime()}")
        dir.mkdirs()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun aSaveIsReportedAndReadsBack() {
        val store = Store(dir)

        assertTrue("a save that worked must say so", store.saveNotes(listOf("واحد", "اثنان")))

        assertEquals(listOf("واحد", "اثنان"), store.loadNotes())
    }

    @Test
    fun thePreviousFileIsKeptAsBackup() {
        val store = Store(dir)
        store.saveNotes(listOf("الأول"))
        val first = File(dir, "notes.json").readText()

        assertTrue(store.saveNotes(listOf("الثاني")))

        val backup = File(dir, "notes.json.bak")
        assertTrue("the file being replaced must be copied first", backup.exists())
        assertEquals("the backup holds the copy that was there before the write", first, backup.readText())
        assertEquals(listOf("الثاني"), store.loadNotes())
    }

    @Test
    fun noTempFileIsLeftBehind() {
        val store = Store(dir)
        store.saveNotes(listOf("واحد"))
        store.saveNotes(listOf("اثنان"))

        val leftovers = dir.listFiles()?.map { it.name }?.filter { it.endsWith(".tmp") } ?: emptyList()
        assertEquals(emptyList<String>(), leftovers)
    }

    @Test
    fun aWriteThatCannotHappenSaysSo() {
        // A path that is a file cannot hold files: every write inside it fails, and the store has
        // to report that instead of pretending.
        val blocked = File(dir, "blocked")
        blocked.createNewFile()
        val store = Store(blocked)

        assertFalse(store.saveNotes(listOf("واحد")))
        assertFalse(store.saveSettings(store.loadSettings().copy(businessName = "متجر")))
        assertNull(store.saveInvoice(Invoice(number = 7)))
        assertNull(store.saveProduct(Product(name = "صنف", price = 1.0)))
    }

    @Test
    fun theInvoicesFileKeepsItsOwnBackupToo() {
        val store = Store(dir)
        val first = store.saveInvoice(Invoice(number = 1, customer = Customer("زبون أول")))
        assertTrue("the first invoice must be written", first != null)

        val second = store.saveInvoice(Invoice(number = 2, customer = Customer("زبون ثاني")))
        assertTrue(first != null && second != null)
        assertEquals(2, store.loadInvoices().size)

        val backup = File(dir, "invoices.json.bak")
        assertTrue(backup.exists())
        // The copy is a whole data file, so it carries the format wrapper too.
        val inBackup = JSONObject(backup.readText()).getJSONArray("items")
        assertEquals("the backup holds the one-invoice file from before the second save", 1, inBackup.length())
    }

    @Test
    fun aDamagedFileComesBackFromItsBackupAndSaysSo() {
        val store = Store(dir)
        store.saveInvoice(Invoice(number = 1, customer = Customer("زبون")))
        store.saveInvoice(Invoice(number = 2))
        assertEquals(1, JSONObject(File(dir, "invoices.json.bak").readText()).getJSONArray("items").length())
        File(dir, "invoices.json").writeText("{ this is not json")

        val reopened = Store(dir)
        val loaded = reopened.loadInvoices()

        assertEquals("the data comes back from the copy kept before the last write", 1, loaded.size)
        assertEquals("زبون", loaded.first().customer.name)
        assertTrue(reopened.recoveredFiles().contains("invoices.json"))
    }

    @Test
    fun aDamagedFileWithNoBackupIsNeverWrittenOver() {
        val empty = File(dir, "no-backup").apply { mkdirs() }
        File(empty, "invoices.json").writeText("{ this is not json")
        val store = Store(empty)

        assertEquals(0, store.loadInvoices().size)
        assertTrue(store.damagedFiles().contains("invoices.json"))
        assertNull("a save must refuse rather than write over a file it cannot read", store.saveInvoice(Invoice(number = 3)))
        assertEquals("{ this is not json", File(empty, "invoices.json").readText())
    }

    @Test
    fun aGoodBackupSurvivesWhenTheFileItProtectsIsDamaged() {
        val damagedDir = File(dir, "damaged").apply { mkdirs() }
        File(damagedDir, "notes.json.bak").writeText(JSONArray(listOf("سليمة")).toString())
        File(damagedDir, "notes.json").writeText("{{{")
        val store = Store(damagedDir)
        assertEquals(listOf("سليمة"), store.loadNotes())
        val goodBackup = File(damagedDir, "notes.json.bak").readText()

        assertTrue(store.saveNotes(listOf("جديدة")))

        assertEquals("the copy of a damaged file must not replace the good one", goodBackup, File(damagedDir, "notes.json.bak").readText())
        assertEquals(listOf("جديدة"), store.loadNotes())
    }

    @Test
    fun everyDataFileSaysWhichFormatWroteIt() {
        val store = Store(dir)
        store.saveInvoice(Invoice(number = 1))
        store.saveCustomer(Customer("زبون"))
        store.saveProduct(Product(name = "صنف", price = 2.0))
        store.saveNotes(listOf("ملاحظة"))
        store.saveSettings(store.loadSettings())

        listOf("invoices.json", "customers.json", "products.json", "notes.json").forEach { name ->
            val root = JSONObject(File(dir, name).readText())
            assertEquals("$name must carry the format", Store.FORMAT, root.getInt("format"))
            assertTrue("$name keeps its records under items", root.getJSONArray("items") != null)
        }
        assertEquals(Store.FORMAT, JSONObject(File(dir, "settings.json").readText()).getInt("format"))
    }

    @Test
    fun aFileFromBeforeTheFormatMarkerStillLoads() {
        // What the app wrote before this change: a bare array, no wrapper.
        File(dir, "notes.json").writeText(JSONArray(listOf("قديمة")).toString())

        val store = Store(dir)

        assertEquals("an old file is data, not damage", listOf("قديمة"), store.loadNotes())
        assertTrue(store.damagedFiles().isEmpty())
    }

    @Test
    fun anOldFileIsUpgradedByTheNextSave() {
        File(dir, "notes.json").writeText(JSONArray(listOf("قديمة")).toString())
        val store = Store(dir)
        assertEquals(listOf("قديمة"), store.loadNotes())

        assertTrue(store.saveNotes(listOf("قديمة", "جديدة")))

        val root = JSONObject(File(dir, "notes.json").readText())
        assertEquals(Store.FORMAT, root.getInt("format"))
        assertEquals(2, root.getJSONArray("items").length())
        assertEquals(listOf("قديمة", "جديدة"), store.loadNotes())
    }

    @Test
    fun aFileFromANewerVersionIsNotReadAndNotWrittenOver() {
        val d = File(dir, "newer").apply { mkdirs() }
        val newer = """{"format":2,"items":[{"id":"x","number":9}]}"""
        File(d, "invoices.json").writeText(newer)
        val store = Store(d)

        assertEquals("a newer file must not be read as our data", 0, store.loadInvoices().size)
        assertTrue(store.newerFiles().contains("invoices.json"))
        assertNull("a newer file must not be replaced", store.saveInvoice(Invoice(number = 3)))
        assertEquals("the file on disk is untouched", newer, File(d, "invoices.json").readText())
    }

    @Test
    fun aNewerFileIsNotReplacedByTheOlderCopyBesideIt() {
        val d = File(dir, "newer-bak").apply { mkdirs() }
        val newer = """{"format":2,"items":[]}"""
        File(d, "invoices.json").writeText(newer)
        File(d, "invoices.json.bak").writeText("[]")
        val store = Store(d)

        assertEquals("an older backup must not stand in for a newer file", 0, store.loadInvoices().size)
        assertNull(store.saveInvoice(Invoice(number = 1)))
        assertEquals(newer, File(d, "invoices.json").readText())
        assertEquals("[]", File(d, "invoices.json.bak").readText())
    }

    @Test
    fun anObjectWithNoRecordsIsDamageNotAnEmptyList() {
        val d = File(dir, "no-items").apply { mkdirs() }
        File(d, "invoices.json").writeText("""{"format":1}""")
        val store = Store(d)

        assertEquals(0, store.loadInvoices().size)
        assertTrue(store.damagedFiles().contains("invoices.json"))
        assertNull("an object with no records is not an empty list to write over", store.saveInvoice(Invoice(number = 1)))
        assertEquals("""{"format":1}""", File(d, "invoices.json").readText())
    }

    @Test
    fun settingsFromANewerVersionAreNotHalfReadAndNotOverwritten() {
        val d = File(dir, "newer-settings").apply { mkdirs() }
        val newer = """{"format":2,"businessName":"متجر جديد","nextNumbers":{"INVOICE":40}}"""
        File(d, "settings.json").writeText(newer)
        val store = Store(d)

        assertEquals("a newer settings file is not half read", "", store.loadSettings().businessName)
        assertTrue(store.newerFiles().contains("settings.json"))
        assertFalse(store.saveSettings(store.loadSettings().copy(businessName = "متجر")))
        assertEquals(newer, File(d, "settings.json").readText())
    }

    @Test
    fun aProductKeepsItsDescriptionAndAnOlderCatalogStillLoads() {
        val store = Store(dir)

        store.saveProduct(Product(name = "دهان أبيض", price = 35.0, unit = "علبة", desc = "عبوة 20 لتر، أبيض مطفي"))

        assertEquals("the description is part of the product", "عبوة 20 لتر، أبيض مطفي", store.loadProducts()[0].desc)

        // A catalog written before the field existed reads back with an empty description.
        File(dir, "products.json").writeText(
            """{"format":1,"items":[{"name":"صنف قديم","price":2.0,"unit":"كغ","money":"USD"}]}"""
        )
        val older = Store(dir).loadProducts()
        assertEquals(1, older.size)
        assertEquals("an old product has no description, and that is normal", "", older[0].desc)
    }
}
