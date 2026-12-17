package lb.kiral.fatura.data

import lb.kiral.fatura.Customer
import lb.kiral.fatura.DocType
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.LineItem
import lb.kiral.fatura.Money
import lb.kiral.fatura.Product
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.DEFAULT_TERMS
import lb.kiral.fatura.LogoPlace
import lb.kiral.fatura.LogoSize
import lb.kiral.fatura.SheetFont
import lb.kiral.fatura.SheetStyle
import lb.kiral.fatura.SheetTemplate
import lb.kiral.fatura.SheetWeight
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Everything lives in plain JSON files in the app's own folder on the phone.
 * No account, no cloud, no server: the files are the database.
 */
class Store(private val dir: File) {

    private val invoicesFile = File(dir, "invoices.json")

    /** The invoices that are not invoices yet: written as he types, and gone once one is saved. */
    private val draftsFile = File(dir, "drafts.json")
    private val customersFile = File(dir, "customers.json")
    private val notesFile = File(dir, "notes.json")
    private val productsFile = File(dir, "products.json")
    private val settingsFile = File(dir, "settings.json")

    /** Files read from their `.bak` this run, so the screen can say the data came back from a copy. */
    private val recovered = mutableSetOf<String>()

    /** Files that exist but neither they nor their `.bak` can be read: writing over them loses data. */
    private val damaged = mutableSetOf<String>()

    /** Files written by a newer version of the app: they are not ours to read, and not ours to replace. */
    private val newer = mutableSetOf<String>()

    fun newerFiles(): Set<String> = newer.toSet()

    fun recoveredFiles(): Set<String> = recovered.toSet()

    fun damagedFiles(): Set<String> = damaged.toSet()

    init {
        if (!dir.exists()) dir.mkdirs()
    }

    // ---------------------------------------------------------------- invoices

    fun loadInvoices(): List<Invoice> {
        val array = readArray(invoicesFile) ?: return emptyList()
        return runCatching {
            (0 until array.length()).map { invoiceFrom(array.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun saveInvoice(invoice: Invoice): Invoice? {
        val stored = if (invoice.id.isBlank()) invoice.copy(id = UUID.randomUUID().toString()) else invoice
        val all = loadInvoices().toMutableList()
        val index = all.indexOfFirst { it.id == stored.id }
        if (index >= 0) all[index] = stored else all.add(0, stored)
        return if (writeText(invoicesFile, invoicesToJson(all))) stored else null
    }

    fun deleteInvoice(id: String): Boolean {
        val all = loadInvoices().filterNot { it.id == id }
        return writeText(invoicesFile, invoicesToJson(all))
    }

    private fun invoicesToJson(invoices: List<Invoice>): String {
        val array = JSONArray()
        invoices.forEach { array.put(invoiceTo(it)) }
        return withFormat(array)
    }

    /**
     * Every data file says which format wrote it, so a later version — or a file picked from
     * outside, in the restore stage — can tell what it is looking at instead of guessing.
     */
    private fun withFormat(items: JSONArray): String =
        JSONObject().put("format", FORMAT).put("items", items).toString()

    private fun invoiceTo(invoice: Invoice): JSONObject = JSONObject().apply {
        put("id", invoice.id)
        put("type", invoice.type.name)
        put("number", invoice.number)
        put("money", invoice.money.name)
        put("customerName", invoice.customer.name)
        put("customerPhone", invoice.customer.phone)
        put("discount", invoice.discount)
        put("note", invoice.note)
        put("date", invoice.date)
        put("paid", invoice.paid)
        val items = JSONArray()
        invoice.items.forEach { item ->
            items.put(
                JSONObject()
                    .put("name", item.name)
                    .put("qty", item.qty)
                    .put("unitPrice", item.unitPrice)
                    .put("desc", item.desc)
            )
        }
        put("items", items)
    }

    private fun invoiceFrom(json: JSONObject): Invoice {
        val itemsJson = json.optJSONArray("items") ?: JSONArray()
        val items = (0 until itemsJson.length()).map { index ->
            val item = itemsJson.getJSONObject(index)
            LineItem(
                name = item.optString("name"),
                qty = item.optInt("qty", 1),
                unitPrice = item.optDouble("unitPrice", 0.0),
                desc = item.optString("desc", "")
            )
        }
        return Invoice(
            id = json.optString("id"),
            type = runCatching { DocType.valueOf(json.optString("type")) }.getOrDefault(DocType.INVOICE),
            number = json.optInt("number", 1),
            money = runCatching { Money.valueOf(json.optString("money")) }.getOrDefault(Money.USD),
            customer = Customer(json.optString("customerName"), json.optString("customerPhone")),
            items = items,
            discount = json.optDouble("discount", 0.0),
            note = json.optString("note"),
            date = json.optLong("date", System.currentTimeMillis()),
            paid = json.optDouble("paid", 0.0)
        )
    }

    // ------------------------------------------------------------------ drafts

    /**
     * The invoices in progress. A draft is the same shape as an invoice but carries no number, so
     * it can never be mistaken for a document he handed to someone, and it can never take a number
     * that a real invoice then repeats.
     */
    fun loadDrafts(): List<Invoice> {
        val array = readArray(draftsFile) ?: return emptyList()
        return runCatching {
            (0 until array.length()).map { invoiceFrom(array.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    /**
     * Writes one draft and hands it back with its id, or null when nothing was written.
     *
     * A draft with no id is a new one and gets an id here, so a second unfinished invoice joins the
     * first instead of replacing it. The number is always stored as zero: the number a draft shows
     * on screen is the next one, and it is only taken when he saves.
     */
    fun saveDraft(draft: Invoice): Invoice? {
        val stored = draft.copy(
            id = draft.id.ifBlank { UUID.randomUUID().toString() },
            number = 0
        )
        val all = loadDrafts().toMutableList()
        val index = all.indexOfFirst { it.id == stored.id }
        if (index >= 0) all[index] = stored else all.add(0, stored)
        return if (writeText(draftsFile, invoicesToJson(all))) stored else null
    }

    fun deleteDraft(id: String): Boolean {
        val all = loadDrafts().filterNot { it.id == id }
        return writeText(draftsFile, invoicesToJson(all))
    }

    // --------------------------------------------------------------- customers

    fun loadCustomers(): List<Customer> {
        val array = readArray(customersFile) ?: return emptyList()
        return runCatching {
            (0 until array.length()).map { index ->
                val json = array.getJSONObject(index)
                Customer(json.optString("name"), json.optString("phone"))
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomer(customer: Customer): Boolean {
        val all = loadCustomers().toMutableList()
        val index = all.indexOfFirst { it.name == customer.name && it.phone == customer.phone }
        if (index >= 0) all[index] = customer else all.add(0, customer)
        val array = JSONArray()
        all.forEach { array.put(JSONObject().put("name", it.name).put("phone", it.phone)) }
        return writeText(customersFile, withFormat(array))
    }

    fun deleteCustomer(customer: Customer): Boolean {
        val all = loadCustomers().filterNot { it.name == customer.name && it.phone == customer.phone }
        val array = JSONArray()
        all.forEach { array.put(JSONObject().put("name", it.name).put("phone", it.phone)) }
        return writeText(customersFile, withFormat(array))
    }

    // ---------------------------------------------------------------- products

    fun loadProducts(): List<Product> {
        val array = readArray(productsFile) ?: return emptyList()
        return runCatching {
            (0 until array.length()).map { index ->
                val json = array.getJSONObject(index)
                Product(
                    name = json.optString("name"),
                    price = json.optDouble("price", 0.0),
                    unit = json.optString("unit", ""),
                    money = runCatching { Money.valueOf(json.optString("money")) }.getOrDefault(Money.USD),
                    // A catalog written before the description existed reads back with an empty one.
                    desc = json.optString("desc", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Saves a product, replacing the one it came from when there is one. Returns the whole catalog, or null when nothing was written. */
    fun saveProduct(product: Product, replacing: Product? = null): List<Product>? {
        val all = loadProducts().toMutableList()
        val index = if (replacing == null) -1 else all.indexOfFirst { it.name == replacing.name && it.unit == replacing.unit }
        if (index >= 0) all[index] = product else all.add(0, product)
        return if (writeText(productsFile, productsToJson(all))) all else null
    }

    fun deleteProduct(product: Product): List<Product>? {
        val all = loadProducts().filterNot { it.name == product.name && it.unit == product.unit }
        return if (writeText(productsFile, productsToJson(all))) all else null
    }

    private fun productsToJson(products: List<Product>): String {
        val array = JSONArray()
        products.forEach { product ->
            array.put(
                JSONObject()
                    .put("name", product.name)
                    .put("price", product.price)
                    .put("unit", product.unit)
                    .put("money", product.money.name)
                    .put("desc", product.desc)
            )
        }
        return withFormat(array)
    }

    // ------------------------------------------------------------------- notes

    /** Seeded with sensible Arabic defaults the first time the app runs; he can change them all. */
    fun loadNotes(): List<String> {
        val array = readArray(notesFile)
        if (array == null) {
            // A file that is there but cannot be read is not an empty list: seeding over it would
            // throw away whatever the salesman wrote, and the .bak is what he would get back.
            if (notesFile.exists()) return DEFAULT_NOTES
            val seeded = DEFAULT_NOTES
            saveNotes(seeded)
            return seeded
        }
        return runCatching {
            (0 until array.length()).map { array.getString(it) }
        }.getOrDefault(DEFAULT_NOTES)
    }

    fun saveNotes(notes: List<String>): Boolean {
        val array = JSONArray()
        notes.forEach { array.put(it) }
        return writeText(notesFile, withFormat(array))
    }

    // ---------------------------------------------------------------- settings

    fun loadSettings(): Settings {
        val json = readObject(settingsFile) ?: return Settings()
        return runCatching {
            val numbers = mutableMapOf<DocType, Int>()
            DocType.entries.forEach { type ->
                numbers[type] = json.optJSONObject("nextNumbers")?.optInt(type.name, 1) ?: 1
            }
            Settings(
                businessName = json.optString("businessName", ""),
                phone = json.optString("phone", ""),
                address = json.optString("address", ""),
                logoPath = json.optString("logoPath", ""),
                defaultMoney = runCatching { Money.valueOf(json.optString("defaultMoney")) }.getOrDefault(Money.USD),
                paper = runCatching { PaperSize.valueOf(json.optString("paper")) }.getOrDefault(PaperSize.A4),
                nextNumbers = numbers,
                skippedVersion = json.optString("skippedVersion", ""),
                termsText = json.optString("termsText", DEFAULT_TERMS),
                soundOn = json.optBoolean("soundOn", true),
                sheet = sheetFrom(json.optJSONObject("sheet"))
            )
        }.getOrDefault(Settings())
    }

    fun saveSettings(settings: Settings): Boolean {
        val numbers = JSONObject()
        settings.nextNumbers.forEach { (type, value) -> numbers.put(type.name, value) }
        val json = JSONObject()
            .put("format", FORMAT)
            .put("businessName", settings.businessName)
            .put("phone", settings.phone)
            .put("address", settings.address)
            .put("logoPath", settings.logoPath)
            .put("defaultMoney", settings.defaultMoney.name)
            .put("paper", settings.paper.name)
            .put("nextNumbers", numbers)
            .put("skippedVersion", settings.skippedVersion)
            .put("termsText", settings.termsText)
            .put("soundOn", settings.soundOn)
            .put("sheet", sheetTo(settings.sheet))
        return writeText(settingsFile, json.toString())
    }

    /**
     * The sheet choice is stored one key per switch, so a file written by an older version still
     * loads: anything missing keeps the template's own default.
     */
    private fun sheetTo(style: SheetStyle): JSONObject = JSONObject()
        .put("template", style.template.name)
        .put("band", style.band)
        .put("bandColor", style.bandColor)
        .put("logo", style.logo)
        .put("address", style.address)
        .put("amountBox", style.amountBox)
        .put("ruled", style.ruled)
        .put("paidRows", style.paidRows)
        .put("signature", style.signature)
        .put("terms", style.terms)
        .put("font", style.font.name)
        .put("weight", style.weight.name)
        .put("ink", style.ink)
        .put("logoSize", style.logoSize.name)
        .put("logoPlace", style.logoPlace.name)

    private fun sheetFrom(json: JSONObject?): SheetStyle {
        if (json == null) return SheetStyle()
        val template = runCatching { SheetTemplate.valueOf(json.optString("template")) }
            .getOrDefault(SheetTemplate.CLASSIC)
        val base = SheetStyle.of(template)
        return base.copy(
            template = template,
            band = json.optBoolean("band", base.band),
            bandColor = json.optLong("bandColor", base.bandColor),
            logo = json.optBoolean("logo", base.logo),
            address = json.optBoolean("address", base.address),
            amountBox = json.optBoolean("amountBox", base.amountBox),
            ruled = json.optBoolean("ruled", base.ruled),
            paidRows = json.optBoolean("paidRows", base.paidRows),
            signature = json.optBoolean("signature", base.signature),
            terms = json.optBoolean("terms", base.terms),
            font = runCatching { SheetFont.valueOf(json.optString("font")) }
                .getOrDefault(base.font),
            weight = runCatching { SheetWeight.valueOf(json.optString("weight")) }
                .getOrDefault(base.weight),
            ink = json.optLong("ink", base.ink),
            logoSize = runCatching { LogoSize.valueOf(json.optString("logoSize")) }
                .getOrDefault(base.logoSize),
            logoPlace = runCatching { LogoPlace.valueOf(json.optString("logoPlace")) }
                .getOrDefault(base.logoPlace)
        )
    }

    /** The next number for a document type, so invoices, quotes and receipts never share a sequence. */
    fun nextNumber(type: DocType, settings: Settings): Int = settings.nextNumbers[type] ?: 1

    // ------------------------------------------------------------------ backup

    /**
     * Every data file's text as it is on the disk, or its `.bak` when the file itself cannot be read.
     * The text goes into the copy untouched, so a copy carries any field this version does not know
     * about instead of dropping it on the way out.
     */
    fun backupFiles(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (name in BackupLogic.FILES) {
            val file = File(dir, name)
            val back = File(dir, name + ".bak")
            // A file that cannot be read is not what a copy should carry: the last whole version
            // beside it is, because that is the one a restore can actually put back. When neither
            // reads, the file stays out of the copy instead of poisoning every other file in it.
            val text = when {
                parses(file) -> readText(file)
                parses(back) -> readText(back)
                else -> null
            }
            if (text != null) out[name] = text
        }
        return out
    }

    /**
     * Puts a copy back: every file in it, or none of them.
     *
     * The copy is checked whole before anything is touched — every file in it has to be readable
     * JSON, and none of them may come from a newer app — because a restore that stops half way is a
     * phone holding half of one day's invoices and half of another's.
     *
     * The files on the phone now are set aside first, so a failure at any point can be undone, and
     * the file being replaced is kept as its `.bak` the same way a normal save keeps it. On success
     * the copies being replaced are dropped, which is the point of a restore.
     */
    fun restoreFiles(files: Map<String, String>): Boolean {
        val wanted = files.filterKeys { it in BackupLogic.FILES }
        if (wanted.isEmpty()) return false
        for ((_, text) in wanted) {
            val root = rootOf(text) ?: return false
            if (formatOf(root) > FORMAT) return false
        }
        val replaced = LinkedHashMap<File, ByteArray?>()  // the file -> what it held before, null if it did not exist
        try {
            for ((name, text) in wanted) {
                val target = File(dir, name)
                val before = if (target.exists()) target.readBytes() else null
                val temp = File(dir, name + ".restore.tmp")
                writeBytes(temp, text.toByteArray(Charsets.UTF_8))
                // The file being replaced stays as its `.bak`, the same promise a normal save makes,
                // and only when it reads: a damaged file must not overwrite the last good copy.
                if (before != null && rootOf(String(before, Charsets.UTF_8)) != null) {
                    writeBytes(File(dir, name + ".bak"), before)
                }
                // Renaming over the file is one step, so there is no moment when the ledger is
                // missing and a phone that dies here still finds a whole file in the morning.
                if (!temp.renameTo(target)) error("the copy could not be put in place")
                replaced[target] = before
            }
            // These files are whole now, whatever they were before: a damaged or newer file is
            // replaced by the copy the salesman looked at and chose.
            wanted.keys.forEach { name ->
                damaged.remove(name)
                newer.remove(name)
            }
            return true
        } catch (t: Throwable) {
            // Put back what was there, file by file, so a restore that stopped half way leaves the
            // phone holding the day it started with and not half of two days.
            for ((target, before) in replaced) {
                runCatching {
                    if (before == null) target.delete() else writeBytes(target, before)
                }
            }
            wanted.keys.forEach { name -> File(dir, name + ".restore.tmp").delete() }
            return false
        }
    }

    // ------------------------------------------------------------------ plumbing

    private fun readText(file: File): String? =
        if (file.exists()) runCatching { file.readText() }.getOrNull() else null

    /**
     * A data file, and the copy of it when the file itself cannot be read.
     *
     * A file that is there and does not parse is not an empty list. Reading it as one is how a
     * damaged file becomes "no invoices" on the screen, and then the next save writes a one-invoice
     * list over it. So: the file first, then its `.bak`; and when neither parses the file is
     * remembered as damaged, and every write to it is refused until the app is restarted.
     */
    private fun readArray(file: File): JSONArray? {
        val root = readRoot(file) ?: return null
        return when (root) {
            // A file written before the format marker was a bare array; it still reads.
            is JSONArray -> root
            is JSONObject -> root.optJSONArray("items") ?: run {
                // An object with no records under it is not an empty list: it is a shape this app
                // does not know, and writing over it would throw away whatever it does hold.
                damaged += file.name
                null
            }
            else -> null
        }
    }

    private fun readObject(file: File): JSONObject? {
        val root = readRoot(file) ?: return null
        if (root is JSONObject) return root
        damaged += file.name
        return null
    }

    /**
     * The root of a data file: the file itself, then its `.bak`. A root that is not an object or an
     * array is treated as damage, not as data to be read as empty.
     */
    private fun readRoot(file: File): Any? {
        val text = readText(file)
        if (text != null) {
            val root = rootOf(text)
            if (root != null) {
                if (formatOf(root) > FORMAT) {
                    // A file from a newer app. Reading it half-way and then writing our older shape
                    // over it is how a newer file gets stranded, and the `.bak` beside it is older
                    // still, so there is nothing here worth falling back to.
                    newer += file.name
                    return null
                }
                return root
            }
        }
        if (!file.exists()) return null
        val fromBackup = readText(File(file.parentFile, file.name + ".bak"))?.let { rootOf(it) }
        if (fromBackup == null) {
            damaged += file.name
            return null
        }
        if (formatOf(fromBackup) > FORMAT) {
            // The copy is from a newer app too. Neither is ours to read or to write over.
            newer += file.name
            return null
        }
        recovered += file.name
        return fromBackup
    }

    /**
     * Which shape wrote this file. A bare array is from before the marker, which is format 0; an
     * object without a marker is a settings file from 0.6.8 and earlier, which is 0 as well.
     */
    private fun formatOf(root: Any?): Int = when (root) {
        is JSONObject -> root.optInt("format", 0)
        is JSONArray -> 0
        else -> 0
    }

    private fun rootOf(text: String): Any? {
        val value = runCatching { JSONTokener(text).nextValue() }.getOrNull()
        return if (value is JSONObject || value is JSONArray) value else null
    }

    /** Whether the file on disk is readable JSON, so a copy of it is worth keeping as the `.bak`. */
    private fun parses(file: File): Boolean = readText(file)?.let { rootOf(it) != null } ?: false

    /**
     * Writes the whole file in one step, and says whether it worked.
     *
     * The text goes to `<name>.tmp`, is flushed to the disk, and only then replaces the file with a
     * rename — so a process that dies half way leaves the old file whole instead of a half-written
     * one.
     *
     * The file being replaced is copied to `<name>.bak` first, through a temp of its own and
     * flushed to the disk like the real write, and only when it parses: copying a damaged file over
     * the last good `.bak` would destroy the only copy in the one moment it is needed.
     *
     * Returns false when nothing was written. A caller that ignores it is claiming a save that did
     * not happen, and for an invoice that is a document the salesman thinks he has and does not.
     */
    private fun writeText(file: File, text: String): Boolean {
        // Writing over a file that cannot be read, or one a newer app wrote, is how data are lost.
        if (file.name in damaged || file.name in newer) return false
        val temp = File(file.parentFile, file.name + ".tmp")
        val backup = File(file.parentFile, file.name + ".bak")
        val backupTemp = File(file.parentFile, file.name + ".bak.tmp")
        return try {
            writeBytes(temp, text.toByteArray(Charsets.UTF_8))
            if (file.exists() && parses(file)) {
                writeBytes(backupTemp, file.readBytes())
                if (!backupTemp.renameTo(backup)) error("the previous file could not be kept")
            }
            // rename is atomic on the phone's filesystem; if it fails, nothing is claimed as saved.
            if (!temp.renameTo(file)) error("the new file could not be put in place")
            true
        } catch (t: Throwable) {
            temp.delete()
            backupTemp.delete()
            false
        }
    }

    /** The bytes on the disk, not just in a buffer, before anything claims they are saved. */
    private fun writeBytes(file: File, bytes: ByteArray) {
        FileOutputStream(file).use { output ->
            output.write(bytes)
            output.flush()
            output.fd.sync()
        }
    }

    companion object {
        /** The shape of the data files this version writes. A file from before this was a bare array. */
        const val FORMAT = 1

        val DEFAULT_NOTES = listOf(
            "شكراً لتعاملكم معنا — الدفع نقداً عند الاستلام",
            "البضاعة المباعة لا تُرد ولا تُستبدل بعد 3 أيام",
            "الأسعار صالحة لمدة 7 أيام من تاريخ العرض",
            "يُرجى التحقق من الكميات عند الاستلام"
        )
    }
}

data class Settings(
    val businessName: String = "",
    val phone: String = "",
    /** Free text, one line per line on the sheet: street, town, anything he wants printed. */
    val address: String = "",
    val logoPath: String = "",
    val defaultMoney: Money = Money.USD,
    val paper: PaperSize = PaperSize.A4,
    val nextNumbers: Map<DocType, Int> = DocType.entries.associateWith { 1 },
    /** A version the user skipped, so the update card does not ask again for it. */
    val skippedVersion: String = "",
    /** The closing line printed on every sheet, editable in the settings. */
    val termsText: String = DEFAULT_TERMS,
    /** His switch for the short sounds. The phone's silent mode still wins over it. */
    val soundOn: Boolean = true,
    /** Which sheet template, and every switch on it. */
    val sheet: SheetStyle = SheetStyle()
)
