package lb.kiral.fatura.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import lb.kiral.fatura.MainActivity
import lb.kiral.fatura.R

/**
 * The line he asked for after a copy, and the one that matters more: the copy that did not happen.
 * The channel is low importance and silent, so a copy a day never turns into noise; a tap on either
 * notice opens the backup section rather than the builder.
 */
object BackupNotify {
    const val CHANNEL = "fawateer-backup"

    /** Read by [MainActivity] to open the backup section instead of the builder. */
    const val OPEN_BACKUP = "openBackup"

    private const val DONE_ID = 4101
    private const val FAILED_ID = 4102

    private val clock = DateTimeFormatter.ofPattern("HH:mm")

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) != null) return
        val channel = NotificationChannel(CHANNEL, "النسخ الاحتياطي", NotificationManager.IMPORTANCE_LOW)
        channel.description = "إشعار بعد كل نسخة احتياطية، وإشعار إذا فشلت"
        channel.setSound(null, null)
        channel.enableVibration(false)
        channel.enableLights(false)
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
    }

    /** A copy landed. One notice replaces the last one, so the shade never fills with old copies. */
    fun done(context: Context, atMs: Long) {
        val at = clock.format(Instant.ofEpochMilli(atMs).atZone(ZoneId.systemDefault()))
        post(context, DONE_ID, "تم أخذ نسخة احتياطية", "نسخة اليوم محفوظة على Google Drive · $at")
    }

    /** A copy did not land. This is the one that has to be visible. */
    fun failed(context: Context, why: String) {
        post(context, FAILED_ID, "تعذّر أخذ النسخة الاحتياطية", why)
    }

    private fun post(context: Context, id: Int, title: String, text: String) {
        val manager = NotificationManagerCompat.from(context)
        // Nothing to show without the permission, and nothing to break either.
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java)
                .putExtra(OPEN_BACKUP, true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { manager.notify(id, notification) }
    }
}
