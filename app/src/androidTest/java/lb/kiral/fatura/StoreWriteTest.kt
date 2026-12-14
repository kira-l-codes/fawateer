package lb.kiral.fatura

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import lb.kiral.fatura.data.Store
import org.json.JSONArray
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
        val inBackup = JSONArray(backup.readText())
        assertEquals("the backup holds the one-invoice file from before the second save", 1, inBackup.length())
    }
}
