package lb.kiral.fatura.data

import lb.kiral.fatura.Customer
import lb.kiral.fatura.DocType
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.LineItem
import lb.kiral.fatura.Money
import lb.kiral.fatura.Product
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.DEFAULT_TERMS
import lb.kiral.fatura.SheetStyle
import lb.kiral.fatura.SheetTemplate
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Everything lives in plain JSON files in the app's own folder on the phone.
 * No account, no cloud, no server: the files are the database.
 */
class Store(private val dir: File) {

    private val invoicesFile = File(dir, "invoices.json")
    private val customersFile = File(dir, "customers.json")
    private val notesFile = File(dir, "notes.json")
    private val productsFile = File(dir, "products.json")
    private val settingsFile = File(dir, "settings.json")

    init {
        if (!dir.exists()) dir.mkdirs()
    }

    // ---------------------------------------------------------------- invoices

    fun loadInvoices(): List<Invoice> {
        val raw = readText(invoicesFile) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { invoiceFrom(array.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun saveInvoice(invoice: Invoice): Invoice {
        val stored = if (invoice.id.isBlank()) invoice.copy(id = UUID.randomUUID().toString()) else invoice
        val all = loadInvoices().toMutableList()
        val index = all.indexOfFirst { it.id == stored.id }
        if (index >= 0) all[index] = stored else all.add(0, stored)
        writeText(invoicesFile, invoicesToJson(all))
        return stored
    }

    fun deleteInvoice(id: String) {
        val all = loadInvoices().filterNot { it.id == id }
        writeText(invoicesFile, invoicesToJson(all))
    }

    private fun invoicesToJson(invoices: List<Invoice>): String {
        val array = JSONArray()
        invoices.forEach { array.put(invoiceTo(it)) }
        return array.toString()
    }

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

    // --------------------------------------------------------------- customers

    fun loadCustomers(): List<Customer> {
        val raw = readText(customersFile) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val json = array.getJSONObject(index)
                Customer(json.optString("name"), json.optString("phone"))
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomer(customer: Customer) {
        val all = loadCustomers().toMutableList()
        val index = all.indexOfFirst { it.name == customer.name && it.phone == customer.phone }
        if (index >= 0) all[index] = customer else all.add(0, customer)
        val array = JSONArray()
        all.forEach { array.put(JSONObject().put("name", it.name).put("phone", it.phone)) }
        writeText(customersFile, array.toString())
    }

    fun deleteCustomer(customer: Customer) {
        val all = loadCustomers().filterNot { it.name == customer.name && it.phone == customer.phone }
        val array = JSONArray()
        all.forEach { array.put(JSONObject().put("name", it.name).put("phone", it.phone)) }
        writeText(customersFile, array.toString())
    }

    // ---------------------------------------------------------------- products

    fun loadProducts(): List<Product> {
        val raw = readText(productsFile) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val json = array.getJSONObject(index)
                Product(
                    name = json.optString("name"),
                    price = json.optDouble("price", 0.0),
                    unit = json.optString("unit", ""),
                    money = runCatching { Money.valueOf(json.optString("money")) }.getOrDefault(Money.USD)
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Saves a product, replacing the one it came from when there is one. Returns the whole catalog. */
    fun saveProduct(product: Product, replacing: Product? = null): List<Product> {
        val all = loadProducts().toMutableList()
        val index = if (replacing == null) -1 else all.indexOfFirst { it.name == replacing.name && it.unit == replacing.unit }
        if (index >= 0) all[index] = product else all.add(0, product)
        writeProducts(all)
        return all
    }

    fun deleteProduct(product: Product): List<Product> {
        val all = loadProducts().filterNot { it.name == product.name && it.unit == product.unit }
        writeProducts(all)
        return all
    }

    private fun writeProducts(products: List<Product>) {
        val array = JSONArray()
        products.forEach { product ->
            array.put(
                JSONObject()
                    .put("name", product.name)
                    .put("price", product.price)
                    .put("unit", product.unit)
                    .put("money", product.money.name)
            )
        }
        writeText(productsFile, array.toString())
    }

    // ------------------------------------------------------------------- notes

    /** Seeded with sensible Arabic defaults the first time the app runs; he can change them all. */
    fun loadNotes(): List<String> {
        val raw = readText(notesFile)
        if (raw == null) {
            val seeded = DEFAULT_NOTES
            saveNotes(seeded)
            return seeded
        }
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { array.getString(it) }
        }.getOrDefault(DEFAULT_NOTES)
    }

    fun saveNotes(notes: List<String>) {
        val array = JSONArray()
        notes.forEach { array.put(it) }
        writeText(notesFile, array.toString())
    }

    // ---------------------------------------------------------------- settings

    fun loadSettings(): Settings {
        val raw = readText(settingsFile) ?: return Settings()
        return runCatching {
            val json = JSONObject(raw)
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

    fun saveSettings(settings: Settings) {
        val numbers = JSONObject()
        settings.nextNumbers.forEach { (type, value) -> numbers.put(type.name, value) }
        val json = JSONObject()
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
        writeText(settingsFile, json.toString())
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
            terms = json.optBoolean("terms", base.terms)
        )
    }

    /** The next number for a document type, so invoices, quotes and receipts never share a sequence. */
    fun nextNumber(type: DocType, settings: Settings): Int = settings.nextNumbers[type] ?: 1

    // ------------------------------------------------------------------ plumbing

    private fun readText(file: File): String? =
        if (file.exists()) runCatching { file.readText() }.getOrNull() else null

    private fun writeText(file: File, text: String) {
        runCatching { file.writeText(text) }
    }

    companion object {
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
