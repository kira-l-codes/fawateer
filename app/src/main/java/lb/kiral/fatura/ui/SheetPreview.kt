package lb.kiral.fatura.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.min

/** How far the page can be pinched. Past this it is stretched pixels, not a bigger read. */
private const val MAX_ZOOM = 5f

/** The zoom at which the page asks for a second, sharper drawing instead of the fitted one. */
private const val SHARP_FROM = 1.6f

/** How long the fingers have to be still before the sharper drawing is made. */
private const val SHARPEN_AFTER_MS = 160L

/**
 * The room the sheet is shown in. The page is fitted to it as before, and then the finger owns it:
 * a pinch makes it bigger or smaller, a drag moves it, and a double tap goes back to the fit or in
 * to [MAX_ZOOM] where it was tapped. The page cannot be thrown off the room: every move is clamped
 * to the drawn page, so the sheet never ends up as a corner of white.
 *
 * [resetKey] is anything that changes what is on the page (the paper, the document type). A new page
 * comes back fitted rather than at the zoom of the page before it.
 */
@Composable
fun SheetStage(
    resetKey: Any?,
    modifier: Modifier = Modifier,
    content: @Composable (renderScale: Float) -> Unit
) {
    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        val viewW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val viewH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        var sheetH by remember(resetKey) { mutableStateOf(0f) }
        var zoom by remember(resetKey) { mutableStateOf(1f) }
        var pan by remember(resetKey) { mutableStateOf(Offset.Zero) }

        // The whole page has to be visible before anything is touched: a preview you have to scroll
        // to see the total is not a preview. The sheet is laid out at full width and scaled down
        // only when it is taller than the room it has.
        val fit = if (sheetH > 0f && sheetH > viewH) viewH / sheetH else 1f

        // A zoomed page drawn from the fitted bitmap is the same pixels stretched, so past a point it
        // is drawn again at twice the width. That redraw is not free: it lays out and paints a bitmap
        // several megapixels wide. Done in the middle of a pinch it costs a frame, and the pinch is
        // felt as a stutter, so it now waits until the fingers have been still for a moment and then
        // sharpens once. While the pinch is moving, nothing recomposes: only the layer's scale and
        // offset change, which the GPU handles on its own.
        var sharp by remember(resetKey) { mutableStateOf(false) }
        LaunchedEffect(resetKey) {
            snapshotFlow { zoom }.collectLatest { at ->
                delay(SHARPEN_AFTER_MS)
                sharp = at >= SHARP_FROM
            }
        }
        val renderScale = if (sharp) 2f else 1f

        /** The furthest the page may be moved at this zoom, so no part of it leaves the room. */
        fun clamped(candidate: Offset, atZoom: Float): Offset {
            val scale = fit * atZoom
            val drawnW = viewW * scale
            val drawnH = sheetH * scale
            val minX = min(0f, viewW - drawnW)
            val minY = min(0f, viewH - drawnH)
            return Offset(candidate.x.coerceIn(minX, 0f), candidate.y.coerceIn(minY, 0f))
        }

        val gestures = Modifier
            .pointerInput(viewW, viewH, sheetH, fit) {
                detectTransformGestures { centroid, move, zoomChange, _ ->
                    val next = (zoom * zoomChange).coerceIn(1f, MAX_ZOOM)
                    val applied = next / zoom
                    // The point under the fingers stays under the fingers: that is what makes a
                    // pinch feel like the page and not like a slider.
                    zoom = next
                    pan = clamped((pan - centroid) * applied + centroid + move, next)
                }
            }
            .pointerInput(viewW, viewH, sheetH, fit) {
                detectTapGestures(onDoubleTap = { at ->
                    if (zoom > 1.01f) {
                        zoom = 1f
                        pan = Offset.Zero
                    } else {
                        val next = 2.5f
                        pan = clamped((pan - at) * (next / zoom) + at, next)
                        zoom = next
                    }
                })
            }

        Column(modifier = Modifier.fillMaxSize().then(gestures)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // Measured without the box's height limit, so the factor is the sheet's real
                    // height against the room it has. Inside the limit it would always report the
                    // room and the factor would always come out 1.
                    // Top, not the default centre: a centred child that is taller than the box is
                    // shifted up, which is what once cut the header off the sheet.
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .onSizeChanged { sheetH = it.height.toFloat() }
                    // Taken about the top-left corner, so the top of the page stays where the page
                    // starts and only the size and the offset change.
                    .graphicsLayer {
                        scaleX = fit * zoom
                        scaleY = fit * zoom
                        translationX = pan.x
                        translationY = pan.y
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
            ) {
                content(renderScale)
            }
        }
    }
}

/**
 * The sheet on the phone, drawn by the same [SheetRenderer] that writes the PDF. There is no second
 * layout to keep in step, so the preview cannot show something the printer will not.
 *
 * [pixelScale] only changes how many pixels the drawing has, never how big it is on screen: the page
 * is asked for twice the width while it is zoomed in, so the text stays sharp.
 */
@Composable
fun SheetPreview(
    invoice: Invoice,
    settings: Settings,
    paper: PaperSize,
    modifier: Modifier = Modifier,
    pixelScale: Float = 1f
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx() * pixelScale }.toInt().coerceIn(120, 2400)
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
