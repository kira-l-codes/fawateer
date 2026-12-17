package lb.kiral.fatura.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The first thing the app shows: the app's name as the hero, and the maker's credit under it.
 *
 * Kira chose this over the two other options drawn for him: the wordmark with «made by kira» in
 * rust under a hairline. Nothing else on the screen, no logo, no progress indicator: the paper is
 * the point, and the app is a beat away.
 */
@Composable
fun SplashScreen() {
    Box(modifier = Modifier.fillMaxSize().background(Paper), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "فاتورتي",
                color = Navy,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            // The hairline is the app's own rule colour, so the splash belongs to the same paper as
            // the invoices it leads to.
            Box(modifier = Modifier.width(200.dp).height(1.dp).background(Line))
            Spacer(Modifier.height(18.dp))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Muted)) { append("made by ") }
                    withStyle(SpanStyle(color = Orange)) { append("kira") }
                },
                fontSize = 18.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
