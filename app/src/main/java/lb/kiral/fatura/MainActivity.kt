package lb.kiral.fatura

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import lb.kiral.fatura.data.Store
import lb.kiral.fatura.ui.FaturaApp
import lb.kiral.fatura.ui.FaturaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(filesDir)
        setContent {
            FaturaTheme {
                FaturaApp(store = store, filesDir = filesDir)
            }
        }
    }
}
