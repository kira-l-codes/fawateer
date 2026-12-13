@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package lb.kiral.fatura.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import lb.kiral.fatura.R

// The palette is sampled from the approved Stitch screens, not eyeballed.
val Paper = Color(0xFFF7F6F2)
val Surface = Color(0xFFFFFFFF)
val Subtle = Color(0xFFF2F1ED)
val Navy = Color(0xFF12263A)
val Muted = Color(0xFF4D6076)
val Line = Color(0xFFE3E0D8)
val Orange = Color(0xFFC05621)
val Tint = Color(0xFFFFEDE7)

// Cairo for everything, Source Code Pro for numbers and references, both as the design sets them.
private val Cairo = FontFamily(
    Font(R.font.cairo, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.cairo, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.cairo, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.cairo, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700)))
)

private val CodePro = FontFamily(
    Font(
        R.font.source_code_pro,
        FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        R.font.source_code_pro,
        FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    )
)

/** The type scale, read off the design's computed styles: size, line height and weight each. */
object FaturaType {
    val headlineLg = TextStyle(fontFamily = Cairo, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = Navy)
    val headlineMd = TextStyle(fontFamily = Cairo, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = Navy)
    val titleLg = TextStyle(fontFamily = Cairo, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = Navy)
    val titleMd = TextStyle(fontFamily = Cairo, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Navy)
    val labelLg = TextStyle(fontFamily = Cairo, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Navy)
    val bodyMd = TextStyle(fontFamily = Cairo, fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal, color = Navy)
    val small = TextStyle(fontFamily = Cairo, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = Navy)
    val monoLg = TextStyle(fontFamily = CodePro, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Navy)
    val monoMd = TextStyle(fontFamily = CodePro, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Navy)
    val monoSm = TextStyle(fontFamily = CodePro, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = Muted)
}

private val FaturaTypography = Typography(
    headlineLarge = FaturaType.headlineLg,
    headlineMedium = FaturaType.headlineMd,
    headlineSmall = FaturaType.titleLg,
    titleLarge = FaturaType.headlineMd,
    titleMedium = FaturaType.titleMd,
    titleSmall = FaturaType.labelLg,
    bodyLarge = FaturaType.bodyMd,
    bodyMedium = FaturaType.bodyMd,
    bodySmall = FaturaType.small,
    labelLarge = FaturaType.labelLg,
    labelMedium = FaturaType.small,
    labelSmall = FaturaType.small
)

private val FaturaColors = lightColorScheme(
    primary = Orange,
    onPrimary = Color.White,
    background = Paper,
    onBackground = Navy,
    surface = Surface,
    onSurface = Navy,
    surfaceVariant = Subtle,
    onSurfaceVariant = Muted,
    secondary = Navy,
    onSecondary = Color.White,
    outline = Line,
    outlineVariant = Line
)

@Composable
fun FaturaTheme(content: @Composable () -> Unit) {
    // The app is Arabic only, so it reads right to left on any phone, whatever the phone's own language is.
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalTextStyle provides FaturaType.bodyMd
    ) {
        MaterialTheme(colorScheme = FaturaColors, typography = FaturaTypography) {
            // Edge-to-edge is enforced on newer Android, so every screen starts below the status bar
            // and stops above the navigation bar, while the paper colour runs behind both.
            Box(modifier = Modifier.fillMaxSize().background(Paper)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    content()
                }
            }
        }
    }
}
