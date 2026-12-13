package lb.kiral.fatura.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Color

val Paper = Color(0xFFF7F4EF)
val Navy = Color(0xFF14243B)
val Orange = Color(0xFFC4551F)
val Muted = Color(0xFF6B7280)
val Line = Color(0xFFE2DCD2)

private val FaturaColors = lightColorScheme(
    primary = Orange,
    onPrimary = Color.White,
    background = Paper,
    onBackground = Navy,
    surface = Color.White,
    onSurface = Navy,
    secondary = Navy,
    onSecondary = Color.White,
    outline = Line
)

@Composable
fun FaturaTheme(content: @Composable () -> Unit) {
    // The app is Arabic only, so it reads right to left on any phone, whatever the phone's own language is.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = FaturaColors, content = content)
    }
}
