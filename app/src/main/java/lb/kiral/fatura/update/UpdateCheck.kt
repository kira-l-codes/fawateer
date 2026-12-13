package lb.kiral.fatura.update

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks the project's own releases for a newer build, so the app can offer the update itself
 * instead of sending the user back to GitHub. The repository is public, so no token is needed.
 */
object UpdateCheck {

    private const val API = "https://api.github.com/repos/kira-l-codes/fawateer/releases/latest"

    data class Release(val tag: String, val apkUrl: String)

    /** Set by a test that needs the app to believe it is an older build than it is. */
    var localVersionOverride: String? = null

    fun latest(): Release? = runCatching {
        val connection = URL(API).openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val tag = json.optString("tag_name").removePrefix("v")
        var apkUrl = ""
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (index in 0 until assets.length()) {
                val asset = assets.getJSONObject(index)
                if (asset.optString("name").endsWith(".apk")) {
                    apkUrl = asset.optString("browser_download_url")
                }
            }
        }
        if (tag.isBlank() || apkUrl.isBlank()) null else Release(tag, apkUrl)
    }.getOrNull()

    fun isNewer(remote: String, local: String): Boolean {
        val remoteParts = remote.split('.').mapNotNull { it.trim().toIntOrNull() }
        val localParts = local.split('.').mapNotNull { it.trim().toIntOrNull() }
        if (remoteParts.isEmpty()) return false
        for (index in 0 until maxOf(remoteParts.size, localParts.size)) {
            val newer = remoteParts.getOrElse(index) { 0 }
            val current = localParts.getOrElse(index) { 0 }
            if (newer != current) return newer > current
        }
        return false
    }
}
