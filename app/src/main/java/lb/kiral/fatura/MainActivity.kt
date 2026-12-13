package lb.kiral.fatura

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import lb.kiral.fatura.ui.BuilderScreen
import lb.kiral.fatura.ui.FaturaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FaturaTheme {
                BuilderScreen()
            }
        }
    }
}
