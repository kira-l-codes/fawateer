package lb.kiral.fatura.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.pdf.SheetRenderer

/**
 * The sheet on the phone, drawn by the same [SheetRenderer] that writes the PDF. There is no second
 * layout to keep in step, so the preview cannot show something the printer will not.
 */
@Composable
fun SheetPreview(invoice: Invoice, settings: Settings, paper: PaperSize, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx() }.toInt().coerceIn(120, 2400)
        val bitmap = remember(invoice, settings, paper, widthPx) {
            val widthMm = SheetRenderer.widthMm(paper)
            val pxPerMm = widthPx / widthMm
            val renderer = SheetRenderer(context, invoice, settings, paper)
            val heightMm = renderer.render(null, pxPerMm)
            val heightPx = (heightMm * pxPerMm).toInt().coerceAtLeast(1)
            val image = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            canvas.drawColor(Color.WHITE)
            renderer.render(canvas, pxPerMm)
            image
        }
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "ورقة " + (if (paper == PaperSize.A4) "A4" else "80mm") + " " + invoice.type.title,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
        )
    }
}
