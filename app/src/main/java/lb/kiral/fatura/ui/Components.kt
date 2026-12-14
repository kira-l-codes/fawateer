package lb.kiral.fatura.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Shared pieces, built to the measurements taken from the approved screens. */

object Dimens {
    val gutter = 16.dp
    val cardRadius = 16.dp
    val fieldRadius = 12.dp
    val chipRadius = 8.dp
    val cardGap = 12.dp
    val rowHeight = 48.dp
    val headerPadV = 12.dp
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().height(1.dp).background(Line))
}

@Composable
fun FaturaTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth().background(Paper)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.gutter, vertical = Dimens.headerPadV)
                .heightIn(min = Dimens.rowHeight),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                CircleIconButton(onClick = onBack)
                Spacer(Modifier.width(12.dp))
            }
            Text(title, style = FaturaType.headlineMd, maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (trailing != null) trailing()
        }
        Hairline()
    }
}

@Composable
fun CircleIconButton(
    onClick: () -> Unit,
    icon: ImageVector = Icons.Outlined.ArrowForward,
    description: String = "رجوع"
) {
    Box(
        modifier = Modifier
            .size(Dimens.rowHeight)
            .background(Surface, CircleShape)
            .border(1.dp, Line, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = Navy, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun FaturaCard(
    modifier: Modifier = Modifier,
    padding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(16.dp),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Surface, RoundedCornerShape(Dimens.cardRadius))
            .border(1.dp, Line, RoundedCornerShape(Dimens.cardRadius))
            .padding(padding),
        content = content
    )
}

/** The design's two-segment switch: a subtle track with the chosen side in ink. */
@Composable
fun SegmentedControl(
    options: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(Subtle, RoundedCornerShape(Dimens.fieldRadius))
            .border(1.dp, Line, RoundedCornerShape(Dimens.fieldRadius))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, (label, selected) ->
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .background(if (selected) Navy else Color.Transparent, RoundedCornerShape(Dimens.chipRadius))
                    .clickable { onSelect(index) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, style = FaturaType.small, color = if (selected) Surface else Muted)
            }
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(Orange, RoundedCornerShape(Dimens.fieldRadius))
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Surface, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = FaturaType.labelLg, color = Surface)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Row(
        modifier = modifier
            .height(Dimens.rowHeight)
            .background(Surface, RoundedCornerShape(Dimens.cardRadius))
            .border(2.dp, Navy, RoundedCornerShape(Dimens.cardRadius))
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Navy, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = FaturaType.labelLg, color = Navy)
    }
}

/** The small bordered action the design puts beside a row, like «اختيار زبون». */
@Composable
fun SmallOutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier = modifier
            .height(Dimens.rowHeight)
            .background(Surface, RoundedCornerShape(Dimens.fieldRadius))
            .border(1.dp, Line, RoundedCornerShape(Dimens.fieldRadius))
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Navy, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = FaturaType.small, color = Navy)
    }
}

/** A field with the design's paper fill, hairline border and 48dp tap height. */
@Composable
fun FaturaField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    style: TextStyle = FaturaType.titleMd,
    prefix: String? = null,
    align: TextAlign = TextAlign.Right,
    imeAction: ImeAction = ImeAction.Next
) {
    // The keyboard walks the form instead of being dismissed between fields: Next moves the focus to
    // the following field, Done (the last field in the form) closes the keyboard.
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = style.copy(color = Navy, textAlign = align),
        maxLines = 1,
        cursorBrush = SolidColor(Orange),
        modifier = modifier,
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onNext = { focusManager.moveFocus(FocusDirection.Next) },
            onDone = { focusManager.clearFocus() }
        ),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.rowHeight)
                    .background(Paper, RoundedCornerShape(Dimens.fieldRadius))
                    .border(1.dp, Line, RoundedCornerShape(Dimens.fieldRadius))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // In this right-to-left layout the first child sits on the right, where the design puts
                // the currency mark: «$ 15.00» reads as the mark first, then the number.
                if (prefix != null) {
                    Text(prefix, style = FaturaType.small, color = Muted)
                    Spacer(Modifier.width(6.dp))
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, style = style, color = Muted)
                    }
                    inner()
                }
            }
        }
    )
}

/** The torn-paper edge the design puts above the totals bar and below the preview page. */
@Composable
fun SerratedEdge(color: Color = Paper, modifier: Modifier = Modifier, toothWidth: Float = 11f) {
    Canvas(modifier = modifier.fillMaxWidth().height(6.dp)) {
        val path = Path()
        val teeth = (size.width / toothWidth).toInt().coerceAtLeast(1)
        val step = size.width / teeth
        path.moveTo(0f, 0f)
        for (i in 0 until teeth) {
            path.lineTo(step * i + step / 2f, size.height)
            path.lineTo(step * (i + 1), 0f)
        }
        path.lineTo(size.width, 0f)
        path.close()
        drawPath(path, color)
    }
}

@Composable
fun LabelValueRow(label: String, value: String, labelStyle: TextStyle = FaturaType.bodyMd, valueStyle: TextStyle = FaturaType.bodyMd) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = labelStyle, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
        Text(value, style = valueStyle, color = Navy, textAlign = TextAlign.Left)
    }
}

@Composable
fun Avatar(letter: String, size: Int = 44, tint: Color = Subtle, textColor: Color = Navy) {
    Box(
        modifier = Modifier.size(size.dp).background(tint, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(letter, style = FaturaType.titleMd, color = textColor)
    }
}

/** One destination in the bottom bar: icon over a label, with the design's ink indicator when active. */
@Composable
fun NavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.height(64.dp).clickable { Sounds.tap(); onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (selected) Navy else Color.Transparent)
        )
        Spacer(Modifier.height(8.dp))
        Icon(icon, contentDescription = label, tint = if (selected) Navy else Muted, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = FaturaType.small, color = if (selected) Navy else Muted)
    }
}

/**
 * The bottom bar from the approved design: three destinations and a raised centre action that starts
 * a new invoice. It belongs to the three root screens only; the builder and the preview are focused
 * flows and keep it out.
 */
@Composable
fun FaturaBottomBar(
    onInvoices: () -> Unit,
    onCustomers: () -> Unit,
    onSettings: () -> Unit,
    onProducts: () -> Unit,
    onNew: () -> Unit,
    invoicesSelected: Boolean = false,
    customersSelected: Boolean = false,
    settingsSelected: Boolean = false,
    productsSelected: Boolean = false
) {
    Box(modifier = Modifier.fillMaxWidth().background(Surface)) {
        Hairline()
        // Five equal slots at a 20% pitch: four destinations and the action's own slot in the
        // middle. Two destinations sit the same distance either side of the centred action and every
        // gap is equal, which four slots could not do.
        Row(modifier = Modifier.fillMaxWidth().padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            NavItem(Icons.Outlined.ReceiptLong, "الفواتير", invoicesSelected, onInvoices, Modifier.weight(1f))
            NavItem(Icons.Outlined.Group, "زبائن", customersSelected, onCustomers, Modifier.weight(1f))
            Spacer(Modifier.weight(1f))
            // Read from the right: الفواتير، زبائن، the action، المنتجات، الإعدادات.
            NavItem(Icons.Outlined.Storefront, "المنتجات", productsSelected, onProducts, Modifier.weight(1f))
            NavItem(Icons.Outlined.Settings, "الإعدادات", settingsSelected, onSettings, Modifier.weight(1f))
        }
        // The action is centred on the bar itself, never on the row: its place comes from the bar's
        // own width, so it lands on the middle of the screen at every width and in either direction.
        // Still raised above the row by the same 12dp, so it keeps its overlapping look.
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-12).dp)
                .size(56.dp)
                .background(Orange, CircleShape)
                .clickable { Sounds.tap(); onNew() },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "فاتورة جديدة", tint = Surface, modifier = Modifier.size(26.dp))
        }
    }
}
