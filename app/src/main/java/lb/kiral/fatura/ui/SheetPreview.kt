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
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import lb.kiral.fatura.R
import lb.kiral.fatura.pdf.SheetOpsPainter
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
            // The layout is the same list of operations the PDF prints; only the scale differs.
            val sheet = SheetRenderer(context, invoice, settings, paper).layout()
            val pxPerMm = widthPx / sheet.widthMm
            val heightPx = (sheet.heightMm * pxPerMm).toInt().coerceAtLeast(1)
            val image = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            canvas.drawColor(Color.WHITE)
            val cairo = ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.DEFAULT
            val mono = ResourcesCompat.getFont(context, R.font.source_code_pro) ?: Typeface.MONOSPACE
            SheetOpsPainter.paint(canvas, sheet, pxPerMm, cairo, mono)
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
