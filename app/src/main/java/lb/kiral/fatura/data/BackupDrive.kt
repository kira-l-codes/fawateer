package lb.kiral.fatura.data

import android.app.PendingIntent
import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class AuthResult {
    data class Token(val token: String) : AuthResult()
    data class Consent(val pending: PendingIntent) : AuthResult()
    data class Failed(val message: String) : AuthResult()
}

/**
 * Asks Google for a short-lived Drive token. The first time it needs his yes on a Google sheet;
 * after that Google answers quietly, and the daily copy runs with the app closed.
 */
object BackupAuth {
    fun request(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(BackupLogic.SCOPE), Scope("email")))
            .build()

    fun toResult(r: AuthorizationResult): AuthResult {
        val pending = r.pendingIntent
        val token = r.accessToken
        return when {
            r.hasResolution() && pending != null -> AuthResult.Consent(pending)
            token != null -> AuthResult.Token(token)
            else -> AuthResult.Failed("تعذّر ربط Google Drive")
        }
    }

    /** For the background worker: blocks until Google answers. */
    fun quiet(context: Context): AuthResult =
        toResult(Tasks.await(Identity.getAuthorizationClient(context).authorize(request())))
}

/** Which Google account is linked, when the last copy was taken, and whether it needs linking again. */
object DrivePrefs {
    private const val FILE = "fawateer-drive"
    private const val EMAIL = "email"
    private const val LAST_MS = "lastMs"
    private const val RECONNECT = "reconnect"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun email(context: Context): String = prefs(context).getString(EMAIL, "") ?: ""
    fun connected(context: Context): Boolean = email(context).isNotBlank()
    fun lastMs(context: Context): Long = prefs(context).getLong(LAST_MS, 0L)
    fun reconnect(context: Context): Boolean = prefs(context).getBoolean(RECONNECT, false)

    fun link(context: Context, email: String) {
        prefs(context).edit().putString(EMAIL, email).putBoolean(RECONNECT, false).apply()
    }

    fun unlink(context: Context) {
        prefs(context).edit().remove(EMAIL).remove(LAST_MS).putBoolean(RECONNECT, false).apply()
    }

    fun setLast(context: Context, atMs: Long) {
        prefs(context).edit().putLong(LAST_MS, atMs).putBoolean(RECONNECT, false).apply()
    }

    fun setReconnect(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(RECONNECT, value).apply()
    }
}

/**
 * The daily copy. Runs about once a day when the phone has internet, even if the app is closed.
 * A phone with nothing in it is not copied: an empty copy would only push a real one out of the seven.
 */
class BackupWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val app = applicationContext
        if (!DrivePrefs.connected(app)) return Result.success()
        val store = Store(app.filesDir)
        val files = store.backupFiles()
        val preview = BackupLogic.read(BackupLogic.bundle(files, System.currentTimeMillis()))
        if (preview is BundleRead.Ok && preview.preview.empty) return Result.success()
        val token = when (val auth = runCatching { BackupAuth.quiet(app) }.getOrElse { return again(app) }) {
            is AuthResult.Token -> auth.token
            is AuthResult.Consent -> {
                needsReconnect(app)
                BackupNotify.failed(app, "انتهى الربط مع Google. افتح الإعدادات ← النسخ الاحتياطي وأعد الربط.")
                return Result.success()
            }
            is AuthResult.Failed -> return again(app)
        }
        return try {
            val now = System.currentTimeMillis()
            BackupApi.uploadAndPrune(token, CopyKind.AUTO, BackupLogic.bundle(files, now), now)
            DrivePrefs.setLast(app, now)
            // The line he asked for: a copy happened, and it can be seen that it happened.
            BackupNotify.done(app, now)
            Result.success()
        } catch (e: BackupApi.DriveException) {
            if (e.code == 401 || e.code == 403) {
                needsReconnect(app)
                BackupNotify.failed(app, "رفض Google الوصول. افتح الإعدادات ← النسخ الاحتياطي وأعد الربط.")
                Result.success()
            } else {
                again(app)
            }
        } catch (e: IOException) {
            again(app)
        }
    }

    private fun needsReconnect(app: Context) = DrivePrefs.setReconnect(app, true)

    /**
     * Retries with Android's own back-off, and says once that today's copy did not land. A failure
     * nobody sees is the one that costs him his invoices, so it is said out loud — on the same
     * notice id, so repeated retries replace the line instead of piling up.
     */
    private fun again(app: Context): Result {
        BackupNotify.failed(app, "تعذّر أخذ النسخة الاحتياطية. منحاول مرة تانية لما يرجع الإنترنت.")
        return Result.retry()
    }
}

object BackupScheduler {
    private const val NAME = "fawateer-drive-daily"

    fun enable(context: Context) {
        val request = PeriodicWorkRequest.Builder(BackupWorker::class.java, 24, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun disable(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(NAME)
    }
}
