package lb.kiral.fatura

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import lb.kiral.fatura.data.BackupNotify
import lb.kiral.fatura.data.Store
import lb.kiral.fatura.ui.FaturaApp
import lb.kiral.fatura.ui.FaturaTheme

class MainActivity : ComponentActivity() {
    // Bumped every time the app is opened from a backup notice, so the backup section comes up
    // even when the app was already running behind the notification.
    private var openBackupTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(BackupNotify.OPEN_BACKUP, false) == true) openBackupTick = 1
        val store = Store(filesDir)
        setContent {
            FaturaTheme {
                FaturaApp(store = store, filesDir = filesDir, openBackupTick = openBackupTick)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(BackupNotify.OPEN_BACKUP, false)) openBackupTick += 1
    }
}
