package lb.kiral.fatura

import lb.kiral.fatura.data.BackupLogic
import lb.kiral.fatura.data.BundleRead
import lb.kiral.fatura.data.CopyKind
import lb.kiral.fatura.data.DriveCopy
import lb.kiral.fatura.data.Store
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class BackupTest {

    // ------------------------------------------------------------------ names and retention

    @Test
    fun namesCarryTheKindAndRoundTrip() {
        val name = BackupLogic.fileName(CopyKind.SAFETY, 0L)
        assertEquals("fawateer-safety-19700101-000000.json", name)
        assertEquals(CopyKind.SAFETY, BackupLogic.kindOf(name))
        assertEquals(CopyKind.AUTO, BackupLogic.kindOf(BackupLogic.fileName(CopyKind.AUTO, 1L)))
        assertNull(BackupLogic.kindOf("notes.json"))
        assertNull(BackupLogic.kindOf("fawateer-auto-nope.json"))
    }

    @Test
    fun listIsReadNewestFirstAndForeignFilesAreIgnored() {
        fun file(id: String, name: String, created: String) =
            """{"id":"$id","name":"$name","createdTime":"$created","size":"120"}"""
        val json = """{"files":[""" + listOf(
            file("a", "fawateer-auto-20261201-100000.json", "2026-12-01T10:00:00.000Z"),
            file("b", "other.txt", "2026-12-05T10:00:00.000Z"),
            file("c", "fawateer-manual-20261203-100000.json", "2026-12-03T10:00:00.000Z")
        ).joinToString(",") + "]}"
        val copies = BackupLogic.parseList(json)
        assertEquals(listOf("c", "a"), copies.map { it.id })
        assertEquals(120L, copies[0].size)
        assertEquals(emptyList<DriveCopy>(), BackupLogic.parseList("{}"))
    }

    @Test
    fun onlyTheNewestSevenAreKeptAndSafetyCopiesAreCountedApart() {
        val autos = (1..9).map { DriveCopy("a$it", "x", CopyKind.AUTO, it * 1000L, 1L) }
        val safeties = (1..4).map { DriveCopy("s$it", "x", CopyKind.SAFETY, it * 1000L, 1L) }
        val manuals = listOf(DriveCopy("m1", "x", CopyKind.MANUAL, 20000L, 1L))
        assertEquals(setOf("a1", "a2", "a3", "s1", "s2"), BackupLogic.toPrune(autos + safeties + manuals).toSet())
        assertEquals(emptyList<String>(), BackupLogic.toPrune(autos.take(7)))
    }

    // ------------------------------------------------------------------ the copy itself

    private fun invoices(vararg types: DocType): String {
        val items = JSONArray()
        types.forEachIndexed { index, type ->
            items.put(JSONObject().put("id", "i$index").put("type", type.name).put("number", index + 1))
        }
        return JSONObject().put("format", Store.FORMAT).put("items", items).toString()
    }

    private fun people(n: Int): String {
        val items = JSONArray()
        for (i in 0 until n) items.put(JSONObject().put("name", "زبون $i").put("phone", "7000000$i"))
        return JSONObject().put("format", Store.FORMAT).put("items", items).toString()
    }

    @Test
    fun aCopyCountsEachKindOfDocumentBeforeAnythingIsReplaced() {
        val files = mapOf(
            "invoices.json" to invoices(DocType.INVOICE, DocType.INVOICE, DocType.QUOTE, DocType.RECEIPT),
            "customers.json" to people(3)
        )
        val read = BackupLogic.read(BackupLogic.bundle(files, 1_000L))
        assertTrue(read is BundleRead.Ok)
        val preview = (read as BundleRead.Ok).preview
        assertEquals(2, preview.invoices)
        assertEquals(1, preview.quotes)
        assertEquals(1, preview.receipts)
        assertEquals(4, preview.documents)
        assertEquals(3, preview.customers)
        assertEquals(1_000L, preview.createdAt)
        assertEquals(files, read.files)
    }

    @Test
    fun aFileFromBeforeTheThreeTypesCountsAsAnInvoice() {
        val old = JSONObject().put("items", JSONArray().put(JSONObject().put("id", "x"))).toString()
        assertEquals(1, BackupLogic.countOf(old, DocType.INVOICE))
        assertEquals(0, BackupLogic.countOf(old, DocType.QUOTE))
    }

    @Test
    fun aCopyFromANewerAppIsRefusedWhole() {
        val files = mapOf("invoices.json" to invoices(DocType.INVOICE))
        val newer = JSONObject(BackupLogic.bundle(files, 0L)).put("format", Store.FORMAT + 1).toString()
        assertEquals(BundleRead.Newer(Store.FORMAT + 1), BackupLogic.read(newer))

        // The marker on the copy is ours, but a file inside it is from a newer app.
        val innerNewer = JSONObject().put("format", Store.FORMAT + 1).put("items", JSONArray()).toString()
        val mixed = BackupLogic.bundle(mapOf("invoices.json" to innerNewer), 0L)
        assertTrue(BackupLogic.read(mixed) is BundleRead.Newer)
    }

    @Test
    fun somethingThatIsNotOneOfOurCopiesIsNotRead() {
        assertEquals(BundleRead.Broken, BackupLogic.read(""))
        assertEquals(BundleRead.Broken, BackupLogic.read("[]"))
        assertEquals(BundleRead.Broken, BackupLogic.read("""{"app":"daftar","bundle":1,"files":{}}"""))
        assertEquals(BundleRead.Broken, BackupLogic.read("""{"app":"fawateer","bundle":1,"files":{}}"""))
    }

    // ------------------------------------------------------------------ putting a copy back

    private fun store(): Pair<Store, File> {
        val dir = Files.createTempDirectory("fawateer-test").toFile()
        return Store(dir) to dir
    }

    @Test
    fun aRestorePutsEveryFileBackAndKeepsThePreviousOneAsBak() {
        val (store, dir) = store()
        assertNotNull(store.saveInvoice(Invoice(id = "", type = DocType.INVOICE, number = 1, customer = Customer("قديم"))))
        val before = File(dir, "invoices.json").readText()

        val copy = BackupLogic.bundle(
            mapOf("invoices.json" to invoices(DocType.QUOTE, DocType.QUOTE), "customers.json" to people(2)),
            5_000L
        )
        val read = BackupLogic.read(copy) as BundleRead.Ok
        assertTrue(store.restoreFiles(read.files))

        assertEquals(2, store.loadInvoices().size)
        assertTrue(store.loadInvoices().all { it.type == DocType.QUOTE })
        assertEquals(2, store.loadCustomers().size)
        assertEquals(before, File(dir, "invoices.json.bak").readText())
        assertFalse(File(dir, "invoices.json.restore.tmp").exists())
        assertFalse(File(dir, "invoices.json.restore.old").exists())
    }

    @Test
    fun aCopyThatCarriesANewerFileIsRefusedAndNothingIsTouched() {
        val (store, dir) = store()
        store.saveInvoice(Invoice(id = "", type = DocType.INVOICE, number = 7, customer = Customer("باقي")))
        val before = File(dir, "invoices.json").readText()

        val newer = JSONObject().put("format", Store.FORMAT + 1).put("items", JSONArray()).toString()
        assertFalse(store.restoreFiles(mapOf("invoices.json" to newer, "customers.json" to people(1))))
        assertEquals(before, File(dir, "invoices.json").readText())
        assertEquals(1, store.loadInvoices().size)
        assertFalse(File(dir, "customers.json").exists())
    }

    @Test
    fun aFileThatIsNotJsonIsRefusedAndNothingIsTouched() {
        val (store, dir) = store()
        store.saveInvoice(Invoice(id = "", type = DocType.INVOICE, number = 7, customer = Customer("باقي")))
        val before = File(dir, "invoices.json").readText()
        assertFalse(store.restoreFiles(mapOf("invoices.json" to "not json at all")))
        assertEquals(before, File(dir, "invoices.json").readText())
    }

    @Test
    fun aRestoreReplacesADamagedFileThatCouldNotBeSavedOver() {
        val (store, dir) = store()
        File(dir, "invoices.json").writeText("{ هذا ليس ملفاً ")
        // A damaged file refuses a normal save, and a restore is the way out of that.
        assertNull(store.saveInvoice(Invoice(id = "", type = DocType.INVOICE, number = 2)))
        assertTrue(store.restoreFiles(BackupLogic.read(
            BackupLogic.bundle(mapOf("invoices.json" to invoices(DocType.INVOICE, DocType.INVOICE)), 0L)
        ).let { (it as BundleRead.Ok).files }))
        assertEquals(2, store.loadInvoices().size)
    }

    @Test
    fun aCopyCarriesTheLastWholeVersionOfADamagedFileAndNeverTheDamagedText() {
        val (store, dir) = store()
        store.saveCustomer(Customer("سامر", "70123456"))
        val whole = File(dir, "customers.json").readText()
        // The file on disk stops reading; its .bak still holds the last whole version.
        File(dir, "customers.json.bak").writeText(whole)
        File(dir, "customers.json").writeText("{ هذا ليس ملفاً ")
        assertEquals(whole, store.backupFiles()["customers.json"])

        // With no whole version beside it, the file stays out of the copy rather than making the
        // whole copy un-restorable.
        File(dir, "customers.json.bak").delete()
        assertNull(store.backupFiles()["customers.json"])
    }

    @Test
    fun theFilesACopyCarriesComeBackExactlyAsTheyAre() {
        val (store, dir) = store()
        store.saveCustomer(Customer("سامر", "70123456"))
        store.saveNotes(listOf("ملاحظة أولى", "ملاحظة ثانية"))
        val files = store.backupFiles()
        assertTrue(files.containsKey("invoices.json") || !File(dir, "invoices.json").exists())
        assertTrue(files.containsKey("customers.json"))
        val read = BackupLogic.read(BackupLogic.bundle(files, 0L)) as BundleRead.Ok
        assertEquals(files["customers.json"], read.files["customers.json"])
        assertEquals(1, read.preview.customers)
    }
}
