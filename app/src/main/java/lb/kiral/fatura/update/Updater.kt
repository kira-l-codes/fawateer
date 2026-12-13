package lb.kiral.fatura.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads the app's own release APK and hands it to the system installer. Nothing is installed
 * silently: the phone shows its own install screen, and when installing from this app is turned off
 * the caller is told so plainly instead of the tap doing nothing.
 */
object Updater {

    private const val AUTHORITY_SUFFIX = ".fileprovider"

    /** Downloads [apkUrl] into the cache and returns the file, reporting progress from 0 to 1. */
    fun download(context: Context, apkUrl: String, onProgress: (Float) -> Unit = {}): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "fawateer-update.apk")
        if (target.exists()) target.delete()

        val connection = URL(apkUrl).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = true
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.setRequestProperty("Accept", "application/octet-stream")
        connection.connect()

        if (connection.responseCode !in 200..299) {
            error("التحميل رجع بخطأ ${connection.responseCode}")
        }
        val total = connection.contentLengthLong
        var copied = 0L
        connection.inputStream.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    copied += read
                    if (total > 0) onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }
        if (target.length() < 1024) error("الملف اللي نزل صغير كتير، ما بيطلع تطبيق كامل")
        onProgress(1f)
        return target
    }

    /** True when the phone allows this app to install packages. */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Sends the user to the one system switch that lets this app install its own update. */
    fun openInstallPermission(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Opens the system installer on the downloaded APK. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
    }
}
