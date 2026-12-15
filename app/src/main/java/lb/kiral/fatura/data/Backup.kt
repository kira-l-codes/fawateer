package lb.kiral.fatura.data

import lb.kiral.fatura.DocType
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The three kinds of copy kept in the app's private Drive folder. */
enum class CopyKind(val id: String, val label: String) {
    AUTO("auto", "تلقائية"),
    MANUAL("manual", "يدوية"),
    SAFETY("safety", "نسخة أمان"),
}

data class DriveCopy(val id: String, val name: String, val kind: CopyKind, val atMs: Long, val size: Long)

/**
 * What a copy holds, counted from the copy itself. The restore screen shows this before anything on
 * the phone is replaced, so the numbers here are the ones the salesman reads before he says yes.
 */
data class BackupPreview(
    val createdAt: Long,
    val format: Int,
    val invoices: Int,
    val quotes: Int,
    val receipts: Int,
    val customers: Int,
    val products: Int,
) {
    val documents: Int get() = invoices + quotes + receipts
    val empty: Boolean get() = documents == 0 && customers == 0 && products == 0
}

/** Reading a copy: it is ours and readable, it came from a newer app, or it cannot be read at all. */
sealed class BundleRead {
    data class Ok(val preview: BackupPreview, val files: Map<String, String>) : BundleRead()
    data class Newer(val format: Int) : BundleRead()
    data object Broken : BundleRead()
}

/**
 * The parts of the Google Drive backup that do not touch the network or the disk: what a copy is
 * called, which copies are past the limit, what goes into one, and what comes back out of it.
 * Kept apart from [BackupApi] so the whole of it can be tested without a phone or a Google account.
 */
object BackupLogic {
    /** The only Drive permission the app asks for: its own hidden folder, never the user's other files. */
    const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"

    const val APP = "fawateer"
    const val BUNDLE = 1

    /** The data files a copy carries, exactly as they sit on the phone. */
    val FILES = listOf(
        "invoices.json",
        "drafts.json",
        "customers.json",
        "products.json",
        "notes.json",
        "settings.json"
    )

    /** Newest daily and manual copies kept, together. Drive never holds more than this many. */
    const val KEEP_COPIES = 7

    /** Newest safety copies kept, apart from the seven, so a restore can be undone a few days later. */
    const val KEEP_SAFETY = 2

    private val nameTime = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.of("UTC"))
    private val shownTime = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    private val nameRe = Regex("^fawateer-(auto|manual|safety)-\\d{8}-\\d{6}\\.json$")

    fun fileName(kind: CopyKind, atMs: Long): String =
        "fawateer-" + kind.id + "-" + nameTime.format(Instant.ofEpochMilli(atMs)) + ".json"

    fun kindOf(name: String): CopyKind? {
        if (!nameRe.matches(name)) return null
        return CopyKind.entries.firstOrNull { name.startsWith("fawateer-" + it.id + "-") }
    }

    /** Reads the Drive "files" answer into copies, newest first. Files that are not ours are ignored. */
    fun parseList(json: String): List<DriveCopy> {
        val arr = JSONObject(json).optJSONArray("files") ?: return emptyList()
        val out = ArrayList<DriveCopy>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val name = o.optString("name")
            val kind = kindOf(name) ?: continue
            val at = runCatching { Instant.parse(o.optString("createdTime")).toEpochMilli() }.getOrDefault(0L)
            out.add(DriveCopy(o.optString("id"), name, kind, at, o.optString("size", "0").toLongOrNull() ?: 0L))
        }
        return out.sortedByDescending { it.atMs }
    }

    /** Ids of the copies to delete: past the newest seven daily/manual copies, and past the newest two safety copies. */
    fun toPrune(copies: List<DriveCopy>): List<String> {
        val regular = copies.filter { it.kind != CopyKind.SAFETY }.sortedByDescending { it.atMs }.drop(KEEP_COPIES)
        val safety = copies.filter { it.kind == CopyKind.SAFETY }.sortedByDescending { it.atMs }.drop(KEEP_SAFETY)
        return (regular + safety).map { it.id }
    }

    fun metadata(name: String): String =
        JSONObject().put("name", name).put("parents", JSONArray().put("appDataFolder")).toString()

    /** The two-part body for a Drive multipart upload: the file's details, then the file itself. */
    fun multipart(metadata: String, content: String, boundary: String): ByteArray {
        val text = "--" + boundary + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n" + metadata +
            "\r\n--" + boundary + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n" + content +
            "\r\n--" + boundary + "--"
        return text.toByteArray(Charsets.UTF_8)
    }

    fun copyTitle(c: DriveCopy, zone: ZoneId = ZoneId.systemDefault()): String =
        shownTime.format(Instant.ofEpochMilli(c.atMs).atZone(zone)) + " · " + c.kind.label

    fun previewTitle(p: BackupPreview, zone: ZoneId = ZoneId.systemDefault()): String =
        shownTime.format(Instant.ofEpochMilli(p.createdAt).atZone(zone))

    /**
     * One copy, as one JSON document: the data files' own text, untouched, so a copy can be put back
     * exactly as it was taken — including any field this version does not know about.
     */
    fun bundle(files: Map<String, String>, createdAt: Long): String {
        val inner = JSONObject()
        for ((name, text) in files) {
            if (name in FILES) inner.put(name, text)
        }
        return JSONObject()
            .put("app", APP)
            .put("bundle", BUNDLE)
            .put("format", Store.FORMAT)
            .put("createdAt", createdAt)
            .put("files", inner)
            .toString()
    }

    /**
     * Reads a copy and counts what is in it. A copy written by a newer app is refused whole, the
     * same way the data files are: refusing to open it is recoverable, half-reading it is not.
     */
    fun read(bundleText: String): BundleRead {
        val root = runCatching { JSONTokener(bundleText).nextValue() }.getOrNull() as? JSONObject
            ?: return BundleRead.Broken
        if (root.optString("app") != APP) return BundleRead.Broken
        if (root.optInt("bundle", 0) != BUNDLE) return BundleRead.Broken
        val format = root.optInt("format", 0)
        if (format > Store.FORMAT) return BundleRead.Newer(format)
        val inner = root.optJSONObject("files") ?: return BundleRead.Broken
        val files = LinkedHashMap<String, String>()
        for (name in FILES) {
            val text = inner.optString(name, "")
            if (text.isBlank()) continue
            val fileFormat = formatOf(text)
            if (fileFormat > Store.FORMAT) return BundleRead.Newer(fileFormat)
            files[name] = text
        }
        if (files.isEmpty()) return BundleRead.Broken
        val createdAt = root.optLong("createdAt", 0L)
        val preview = BackupPreview(
            createdAt = createdAt,
            format = format,
            invoices = countOf(files["invoices.json"], DocType.INVOICE),
            quotes = countOf(files["invoices.json"], DocType.QUOTE),
            receipts = countOf(files["invoices.json"], DocType.RECEIPT),
            customers = countOf(files["customers.json"], null),
            products = countOf(files["products.json"], null)
        )
        return BundleRead.Ok(preview, files)
    }

    /** How many records a data file holds, and for the invoice file, how many of one document type. */
    fun countOf(text: String?, type: DocType?): Int {
        if (text == null) return 0
        val root = runCatching { JSONTokener(text).nextValue() }.getOrNull() ?: return 0
        val items = when (root) {
            is JSONArray -> root
            is JSONObject -> root.optJSONArray("items") ?: return 0
            else -> return 0
        }
        if (type == null) return items.length()
        var n = 0
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            // A record with no type is an invoice: that is what every file before the three types held.
            val name = o.optString("type", DocType.INVOICE.name)
            if (name == type.name) n++
        }
        return n
    }

    private fun formatOf(text: String): Int {
        val root = runCatching { JSONTokener(text).nextValue() }.getOrNull()
        return if (root is JSONObject) root.optInt("format", 0) else 0
    }
}
