package lb.kiral.fatura.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Talks to Google Drive over plain HTTPS. Everything lives in the app's hidden appDataFolder. */
object BackupApi {
    private const val FILES = "https://www.googleapis.com/drive/v3/files"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart"
    private const val MAX_BYTES = 20 * 1024 * 1024

    class DriveException(val code: Int, message: String) : Exception(message)

    private fun open(url: String, token: String, method: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("Authorization", "Bearer $token")
        return c
    }

    private fun read(c: HttpURLConnection): String {
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
        if (bytes.size > MAX_BYTES) throw DriveException(code, "too big")
        val text = String(bytes, Charsets.UTF_8)
        if (code !in 200..299) throw DriveException(code, text.take(200))
        return text
    }

    fun list(token: String): List<DriveCopy> {
        val fields = URLEncoder.encode("files(id,name,createdTime,size)", "UTF-8")
        val c = open("$FILES?spaces=appDataFolder&pageSize=100&fields=$fields", token, "GET")
        return BackupLogic.parseList(read(c))
    }

    fun upload(token: String, name: String, json: String): String {
        val boundary = "fawateer" + System.currentTimeMillis().toString(36)
        val body = BackupLogic.multipart(BackupLogic.metadata(name), json, boundary)
        val c = open(UPLOAD, token, "POST")
        c.doOutput = true
        c.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        c.setFixedLengthStreamingMode(body.size)
        c.outputStream.use { it.write(body) }
        return JSONObject(read(c)).optString("id")
    }

    fun download(token: String, id: String): String =
        read(open("$FILES/" + URLEncoder.encode(id, "UTF-8") + "?alt=media", token, "GET"))

    fun delete(token: String, id: String) {
        read(open("$FILES/" + URLEncoder.encode(id, "UTF-8"), token, "DELETE"))
    }

    /** Saves a copy, then deletes the ones past the limit. A failed clean-up never fails the copy. */
    fun uploadAndPrune(token: String, kind: CopyKind, json: String, nowMs: Long) {
        upload(token, BackupLogic.fileName(kind, nowMs), json)
        try {
            BackupLogic.toPrune(list(token)).forEach { delete(token, it) }
        } catch (e: Exception) {
            // The next copy tries again.
        }
    }

    /** The account's address, only to show which account is linked. Empty when it cannot be read. */
    fun email(token: String): String = try {
        JSONObject(read(open("https://www.googleapis.com/oauth2/v3/userinfo", token, "GET"))).optString("email")
    } catch (e: Exception) {
        ""
    }
}
