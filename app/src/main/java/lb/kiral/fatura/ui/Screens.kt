package lb.kiral.fatura.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lb.kiral.fatura.BuildConfig
import lb.kiral.fatura.Customer
import lb.kiral.fatura.DocType
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.Money
import lb.kiral.fatura.DEFAULT_TERMS
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.R
import lb.kiral.fatura.LogoPlace
import lb.kiral.fatura.LogoSize
import lb.kiral.fatura.SheetFont
import lb.kiral.fatura.SheetStyle
import lb.kiral.fatura.SheetWeight
import lb.kiral.fatura.SheetTemplate
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.pdf.InvoicePdf
import lb.kiral.fatura.formatDate
import lb.kiral.fatura.formatMoneyUi
import lb.kiral.fatura.ltr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ------------------------------------------------------------------ preview

@Composable
fun PreviewScreen(
    invoice: Invoice,
    settings: Settings,
    paper: PaperSize,
    onPaperChange: (PaperSize) -> Unit,
    onTypeChange: (DocType) -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onSavePdf: () -> Unit,
    savedPdf: android.net.Uri?,
    onOpenSavedPdf: () -> Unit,
    onSheetChange: (SheetStyle) -> Unit,
    onBack: () -> Unit
) {
    var askAboutEmpty by remember { mutableStateOf(false) }
    // The sheet of options sits over the bottom of the screen, so the page he is changing stays in
    // sight above it and every tap shows its own result on the invoice itself.
    var customise by remember { mutableStateOf(false) }
    val hasNothingInIt = invoice.items.none { item ->
        item.name.isNotBlank() || item.unitPrice > 0.0 || item.qty > 1
    }

    if (askAboutEmpty) {
        AlertDialog(
            onDismissRequest = { askAboutEmpty = false },
            containerColor = Surface,
            shape = RoundedCornerShape(Dimens.cardRadius),
            title = { Text("الفاتورة بلا أصناف", style = FaturaType.headlineMd) },
            text = { Text("ما في ولا صنف بالفاتورة. بتحب تحفظها مع هيك؟", style = FaturaType.bodyMd, color = Muted) },
            confirmButton = {
                TextButton(onClick = { askAboutEmpty = false; onSavePdf() }) { Text("حفظ", style = FaturaType.labelLg, color = Orange) }
            },
            dismissButton = {
                TextButton(onClick = { askAboutEmpty = false }) { Text("رجوع", style = FaturaType.labelLg, color = Muted) }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            FaturaTopBar(title = previewTitle(invoice.type), onBack = onBack)
            // Which of the three documents this sheet is. They are the same three the builder
            // switches between, and they switch here too: a row of chips that looks like a switch
            // and does nothing is a lie to whoever taps it.
            DocTypeChips(selected = invoice.type, onSelect = onTypeChange)

            // The page fits the room it has, and then the finger owns it: pinch to zoom, drag to
            // move. The buttons below stay outside the gesture area, so a zoomed page never swallows
            // a tap meant for share, save or print.
            SheetStage(
                resetKey = paper to invoice.type,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.gutter, vertical = 12.dp)
            ) { renderScale ->
                InvoicePage(invoice = invoice, settings = settings, paper = paper, renderScale = renderScale)
                SerratedEdge(color = Surface)
            }

            Column(modifier = Modifier.fillMaxWidth().background(Surface)) {
                Hairline()
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter, vertical = 12.dp)) {
                    // Paper size sits next to the actions, where it is used.
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("الورق", style = FaturaType.labelLg, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                        SegmentedControl(
                            options = PaperSize.entries.map { it.label to (paper == it) },
                            onSelect = { index -> onPaperChange(PaperSize.entries[index]) }
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(Dimens.chipRadius))
                                .border(1.dp, Line, RoundedCornerShape(Dimens.chipRadius))
                                .clickable { customise = true }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.Palette,
                                contentDescription = null,
                                tint = Navy,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("تخصيص", style = FaturaType.labelLg, color = Navy)
                        }
                    }
                    if (savedPdf != null) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Tint, RoundedCornerShape(Dimens.chipRadius))
                                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF2F7A3E),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "تم حفظ الملف في التنزيلات",
                                style = FaturaType.bodyMd,
                                color = Navy,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Right
                            )
                            Text(
                                "فتح",
                                style = FaturaType.labelLg,
                                color = Orange,
                                modifier = Modifier
                                    .clickable { onOpenSavedPdf() }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(text = "مشاركة PDF", onClick = onShare, icon = Icons.Outlined.Share)
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(
                            text = "طباعة",
                            onClick = onPrint,
                            modifier = Modifier.weight(1f),
                            icon = Icons.Outlined.Print
                        )
                        SecondaryButton(
                            text = "حفظ PDF",
                            onClick = { if (hasNothingInIt) askAboutEmpty = true else onSavePdf() },
                            modifier = Modifier.weight(1f),
                            icon = Icons.Outlined.FileDownload
                        )
                    }
                }
            }
        }
        // The sheet of options is a child of the screen's box, not of the column, so it sits over
        // the bottom of the screen and covers the buttons instead of pushing them up.
        if (customise) {
            // Tapping the page itself closes the sheet: the page is the thing he wants to look at,
            // so it is also the way out.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { customise = false }
            )
            CustomiseSheet(
                style = settings.sheet,
                onChange = onSheetChange,
                onDone = { customise = false },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

/**
 * The type controls for the printed sheet: the family, how heavy it is, and the ink it is printed
 * in. Every choice is written straight into the settings, so the page above redraws while he taps
 * and what he saves is what he saw.
 */
@Composable
private fun CustomiseSheet(
    style: SheetStyle,
    onChange: (SheetStyle) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            // Five groups would fill the screen on their own; the sheet takes the lower part of it and
            // scrolls, so the page he is changing stays in sight above.
            .fillMaxHeight(0.62f)
            .background(Surface, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(start = Dimens.gutter, end = Dimens.gutter, top = 10.dp, bottom = 20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(Line)
                .align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("تخصيص", style = FaturaType.titleMd, color = Navy, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
            Text(
                "تم",
                style = FaturaType.labelLg,
                color = Orange,
                modifier = Modifier.clickable { onDone() }.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(6.dp))

        Text("الخط", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetFont.entries.forEach { font ->
                val chosen = style.font == font
                Text(
                    font.title,
                    style = FaturaType.bodyMd.copy(fontFamily = sheetFontFamily(font)),
                    color = if (chosen) Color.White else Navy,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(Dimens.chipRadius))
                        .background(if (chosen) Navy else Paper)
                        .border(1.dp, if (chosen) Navy else Line, RoundedCornerShape(Dimens.chipRadius))
                        .clickable { onChange(style.copy(font = font)) }
                        .padding(vertical = 10.dp),
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("الوزن", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
        Spacer(Modifier.height(6.dp))
        SegmentedControl(
            options = SheetWeight.entries.map { it.title to (style.weight == it) },
            onSelect = { index -> onChange(style.copy(weight = SheetWeight.entries[index])) },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))
        Text("اللون", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SheetStyle.INK_COLORS.forEach { ink ->
                val chosen = style.ink == ink.argb
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(ink.argb))
                        .border(if (chosen) 2.dp else 0.dp, if (chosen) Orange else Color.Transparent, CircleShape)
                        .clickable { onChange(style.copy(ink = ink.argb)) }
                        // The swatch has no word of its own, so it carries its name for anyone who
                        // cannot see the colour, and for the capture that checks the sheet.
                        .semantics { contentDescription = ink.title }
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("الحجم", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
        Spacer(Modifier.height(6.dp))
        SegmentedControl(
            options = LogoSize.entries.map { it.title to (style.logoSize == it) },
            onSelect = { index -> onChange(style.copy(logoSize = LogoSize.entries[index])) },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))
        Text("الموضع", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
        Spacer(Modifier.height(6.dp))
        SegmentedControl(
            options = LogoPlace.entries.map { it.title to (style.logoPlace == it) },
            onSelect = { index -> onChange(style.copy(logoPlace = LogoPlace.entries[index])) },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(10.dp))
        // «بدون لوغو» is the sheet's own logo switch, said the way he asked for it: on means the
        // header prints without a mark at all.
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "بدون لوغو",
                style = FaturaType.bodyMd,
                color = Navy,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Right
            )
            Switch(
                checked = !style.logo,
                onCheckedChange = { without -> onChange(style.copy(logo = !without)) },
                colors = SwitchDefaults.colors(checkedTrackColor = Orange)
            )
        }
    }
}

/** The family a chip is drawn in, so the name of a font is shown in that font. */
private fun sheetFontFamily(font: SheetFont): FontFamily = when (font) {
    SheetFont.ALMARAI -> FontFamily(Font(R.font.almarai_regular))
    SheetFont.CAIRO -> FontFamily(Font(R.font.cairo))
    SheetFont.ZAIN -> FontFamily(Font(R.font.zain_regular))
}

@Composable
private fun InvoicePage(invoice: Invoice, settings: Settings, paper: PaperSize, renderScale: Float) {
    // Drawn by the same renderer that writes the PDF: one drawing, so the preview and the printed
    // page cannot show different things.
    SheetPreview(
        invoice = invoice,
        settings = settings,
        paper = paper,
        pixelScale = renderScale,
        modifier = Modifier
            .fillMaxWidth(if (paper == PaperSize.RECEIPT_80) 0.86f else 1f)
            .clip(RoundedCornerShape(Dimens.cardRadius))
    )
}

@Composable
private fun DocTypeChips(selected: DocType, onSelect: (DocType) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        DocType.entries.forEach { type ->
            val on = type == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(Dimens.chipRadius))
                    .background(if (on) Orange else Surface)
                    .border(1.dp, if (on) Orange else Line, RoundedCornerShape(Dimens.chipRadius))
                    .clickable { if (!on) onSelect(type) }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(type.title, style = FaturaType.labelLg, color = if (on) Surface else Navy)
            }
        }
    }
}

@Composable
private fun TypeChip(text: String) {
    Box(
        modifier = Modifier
            .background(Subtle, RoundedCornerShape(Dimens.chipRadius))
            .border(1.dp, Line, RoundedCornerShape(Dimens.chipRadius))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, style = FaturaType.small, color = Muted, maxLines = 1)
    }
}

// ---------------------------------------------------------------- customers

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CustomersScreen(
    customers: List<Customer>,
    invoices: List<Invoice> = emptyList(),
    onPick: (Customer) -> Unit,
    onAdd: (Customer) -> Unit,
    onDelete: (Customer) -> Unit,
    onBack: () -> Unit,
    showBack: Boolean = false
) {
    var query by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    // Deleting a customer is a long press plus a question, not a bin sitting on every row where a
    // thumb can find it by accident.
    var confirmDelete by remember { mutableStateOf<Customer?>(null) }

    confirmDelete?.let { doomed ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Surface,
            shape = RoundedCornerShape(Dimens.cardRadius),
            title = { Text("حذف " + doomed.name + "؟", style = FaturaType.headlineMd) },
            text = { Text("رح ينحذف من قائمة الزبائن. الفواتير المحفوظة ما بتتأثر.", style = FaturaType.bodyMd, color = Muted) },
            confirmButton = {
                TextButton(onClick = { Sounds.done(); onDelete(doomed); confirmDelete = null }) {
                    Text("حذف", style = FaturaType.labelLg, color = Orange)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text("رجوع", style = FaturaType.labelLg, color = Muted)
                }
            }
        )
    }

    val shown = customers.filter { it.name.contains(query, true) || it.phone.contains(query) }

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            FaturaTopBar(
                title = "اختيار زبون",
                // The way back to a half-filled draft matters more than a tidier header.
                onBack = if (showBack) onBack else null,
                trailing = {
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .background(Orange, RoundedCornerShape(Dimens.fieldRadius))
                            .clickable { adding = !adding }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("زبون جديد", style = FaturaType.small, color = Surface)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = Surface, modifier = Modifier.size(18.dp))
                    }
                }
            )
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dimens.gutter)
            ) {
                Spacer(Modifier.height(16.dp))
                SearchField(value = query, onValueChange = { query = it }, placeholder = "ابحث عن زبون")
                Spacer(Modifier.height(12.dp))

                if (shown.isEmpty()) {
                    Text(
                        "ما في زبائن بعد",
                        style = FaturaType.bodyMd,
                        color = Muted,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        textAlign = TextAlign.Center
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Surface, RoundedCornerShape(Dimens.cardRadius))
                            .border(1.dp, Line, RoundedCornerShape(Dimens.cardRadius))
                    ) {
                        shown.forEachIndexed { index, customer ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = { onPick(customer) },
                                        onLongClick = { confirmDelete = customer }
                                    )
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Avatar(customer.name.trim().take(1).ifBlank { "؟" }, tint = if (index == 0) Tint else Subtle)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        customer.name,
                                        style = FaturaType.titleMd,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Right
                                    )
                                    if (customer.phone.isNotBlank()) {
                                        Text(
                                            ltr(customer.phone),
                                            style = FaturaType.bodyMd,
                                            color = Muted,
                                            modifier = Modifier.fillMaxWidth(),
                                            textAlign = TextAlign.Right
                                        )
                                    }
                                    // The date of the last document for this customer, and an honest
                                    // line when there is none rather than an empty row.
                                    val last = invoices
                                        .filter {
                                            it.customer.name.trim() == customer.name.trim() &&
                                                it.customer.phone.trim() == customer.phone.trim()
                                        }
                                        .maxOfOrNull { it.date }
                                    Text(
                                        if (last == null) "ما في فواتير بعد" else "آخر فاتورة " + ltr(formatDate(last)),
                                        style = FaturaType.small,
                                        color = Muted,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Right
                                    )
                                }
                            }
                            if (index != shown.lastIndex) Hairline()
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }

        if (adding) {
            // The design opens the new customer as a sheet from the bottom, with the name, the phone
            // and the save button all in view. The inline card pushed the save button below the fold.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Navy.copy(alpha = 0.28f))
                    .clickable { adding = false }
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Surface, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .padding(horizontal = Dimens.gutter, vertical = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("زبون جديد", style = FaturaType.headlineMd, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                    Box(
                        modifier = Modifier.size(36.dp).clickable { adding = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "إغلاق", tint = Muted, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("الاسم", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                Spacer(Modifier.height(6.dp))
                FaturaField(value = name, onValueChange = { name = it }, placeholder = "مثال: متجر البركة")
                Spacer(Modifier.height(12.dp))
                Text("رقم الهاتف", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                Spacer(Modifier.height(6.dp))
                FaturaField(
                    value = phone,
                    onValueChange = { phone = it },
                    placeholder = "+961 70 000 000",
                    style = FaturaType.monoMd.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                )
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    text = "حفظ الزبون",
                    onClick = {
                        if (name.isNotBlank()) {
                            onAdd(Customer(name.trim(), phone.trim()))
                            name = ""
                            phone = ""
                            adding = false
                        }
                    }
                )
            }
        }
    }
}

// ----------------------------------------------------------------- invoices

@Composable
fun InvoicesScreen(
    invoices: List<Invoice>,
    drafts: List<Invoice> = emptyList(),
    onOpen: (Invoice) -> Unit,
    onEdit: (Invoice) -> Unit,
    onDelete: (Invoice) -> Unit,
    onOpenDraft: (Invoice) -> Unit = {},
    onDeleteDraft: (Invoice) -> Unit = {},
    onNew: () -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    // The row whose actions are showing, by id, so it stays put while the list is redrawn.
    var actionsFor by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<Invoice?>(null) }
    var draftToDelete by remember { mutableStateOf<Invoice?>(null) }
    // The invoices in progress sit above the real ones and answer to the same search box.
    val shownDrafts = drafts.filter {
        it.customer.name.contains(query, true) ||
            it.items.any { item -> item.name.contains(query, true) }
    }
    val grouped = invoices
        .filter {
            it.customer.name.contains(query, true) ||
                it.number.toString().contains(query) ||
                it.items.any { item -> item.name.contains(query, true) }
        }
        .groupBy { SimpleDateFormat("MM/yyyy", Locale.US).format(Date(it.date)) }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = Surface,
            shape = RoundedCornerShape(Dimens.cardRadius),
            title = {
                Text(
                    "حذف ${target.type.title}؟",
                    style = FaturaType.headlineMd,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Right
                )
            },
            text = {
                Text(
                    "لا يمكن الرجوع بعد الحذف.",
                    style = FaturaType.bodyMd,
                    color = Muted,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Right
                )
            },
            confirmButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(Dimens.chipRadius))
                        .background(Orange)
                        .clickable {
                            onDelete(target)
                            deleteTarget = null
                        }
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Text("حذف", style = FaturaType.labelLg, color = Surface)
                }
            },
            dismissButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(Dimens.chipRadius))
                        .border(1.dp, Line, RoundedCornerShape(Dimens.chipRadius))
                        .clickable { deleteTarget = null }
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Text("إلغاء", style = FaturaType.labelLg, color = Navy)
                }
            }
        )
    }

    draftToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { draftToDelete = null },
            containerColor = Surface,
            shape = RoundedCornerShape(Dimens.cardRadius),
            title = {
                Text(
                    "حذف المسودة؟",
                    style = FaturaType.headlineMd,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Right
                )
            },
            text = {
                Text(
                    "المسودة مش فاتورة، وما انحفظت. إذا حذفتها بيروح يلي كتبته فيها.",
                    style = FaturaType.bodyMd,
                    color = Muted,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Right
                )
            },
            confirmButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(Dimens.chipRadius))
                        .background(Orange)
                        .clickable {
                            onDeleteDraft(target)
                            draftToDelete = null
                        }
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Text("حذف", style = FaturaType.labelLg, color = Surface)
                }
            },
            dismissButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(Dimens.chipRadius))
                        .border(1.dp, Line, RoundedCornerShape(Dimens.chipRadius))
                        .clickable { draftToDelete = null }
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Text("إلغاء", style = FaturaType.labelLg, color = Navy)
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            FaturaTopBar(title = "الفواتير")
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dimens.gutter)) {
                Spacer(Modifier.height(16.dp))
                SearchField(value = query, onValueChange = { query = it }, placeholder = "ابحث برقم الفاتورة أو اسم الزبون")
                Spacer(Modifier.height(12.dp))

                if (invoices.isEmpty() && drafts.isEmpty()) {
                    Text(
                        "ما في فواتير بعد",
                        style = FaturaType.bodyMd,
                        color = Muted,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        textAlign = TextAlign.Center
                    )
                }

                if (shownDrafts.isNotEmpty()) {
                    Text(
                        "مسودات",
                        style = FaturaType.labelLg,
                        color = Muted,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        textAlign = TextAlign.Right
                    )
                    shownDrafts.forEach { draft ->
                        DraftRow(
                            draft = draft,
                            expanded = actionsFor == draft.id,
                            onClick = { onOpenDraft(draft) },
                            onLongPress = { actionsFor = if (actionsFor == draft.id) "" else draft.id },
                            onDelete = {
                                actionsFor = ""
                                draftToDelete = draft
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                }

                grouped.forEach { (month, monthInvoices) ->
                    Text(
                        month,
                        style = FaturaType.labelLg,
                        color = Muted,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        textAlign = TextAlign.Right
                    )
                    monthInvoices.forEach { invoice ->
                        InvoiceRow(
                            invoice = invoice,
                            expanded = actionsFor == invoice.id,
                            onClick = {
                                if (actionsFor == invoice.id) actionsFor = "" else onOpen(invoice)
                            },
                            onLongPress = { actionsFor = if (actionsFor == invoice.id) "" else invoice.id },
                            onEdit = {
                                actionsFor = ""
                                onEdit(invoice)
                            },
                            onDelete = {
                                actionsFor = ""
                                deleteTarget = invoice
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InvoiceRow(
    invoice: Invoice,
    expanded: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (expanded) Subtle else Surface, RoundedCornerShape(Dimens.cardRadius))
                .border(1.dp, if (expanded) Navy else Line, RoundedCornerShape(Dimens.cardRadius))
                // A tap opens the document, a press and hold shows what can be done with it.
                .combinedClickable(onClick = onClick, onLongClick = onLongPress)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        invoice.customer.name.ifBlank { "بلا زبون" },
                        style = FaturaType.titleMd,
                        modifier = Modifier.weight(1f, fill = false),
                        textAlign = TextAlign.Right,
                        // Two lines at a large system font, and an ellipsis if it still does not fit:
                        // a customer name is never silently cut.
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    // The hash and the digits are isolated together, so the hash cannot jump to the other end.
                    Text(ltr("#" + invoice.number.toString().padStart(4, '0')), style = FaturaType.monoSm)
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TypeChip(invoice.type.title)
                    Spacer(Modifier.width(6.dp))
                    Text(ltr(formatDate(invoice.date)), style = FaturaType.bodyMd, color = Muted)
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(formatMoneyUi(invoice.total, invoice.money), style = FaturaType.titleLg, maxLines = 1)
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .align(Alignment.End)
                    .widthIn(min = 168.dp)
                    .background(Surface, RoundedCornerShape(Dimens.cardRadius))
                    .border(1.dp, Line, RoundedCornerShape(Dimens.cardRadius))
            ) {
                RowAction(text = "تعديل", icon = Icons.Outlined.Edit, danger = false, onClick = onEdit)
                Hairline()
                RowAction(text = "حذف", icon = Icons.Outlined.DeleteOutline, danger = true, onClick = onDelete)
            }
        }
    }
}

/**
 * A row for an invoice in progress. It carries «مسودة» instead of a number, in the app's own
 * warning colour, so it can never be read as a document that was handed to a customer.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DraftRow(
    draft: Invoice,
    expanded: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onDelete: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (expanded) Subtle else Surface, RoundedCornerShape(Dimens.cardRadius))
                .border(1.dp, if (expanded) Navy else Orange.copy(alpha = 0.45f), RoundedCornerShape(Dimens.cardRadius))
                // A tap reopens it in the editor where he left it; a hold offers to throw it away.
                .combinedClickable(onClick = onClick, onLongClick = onLongPress)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        draft.customer.name.ifBlank { "بلا زبون" },
                        style = FaturaType.titleMd,
                        modifier = Modifier.weight(1f, fill = false),
                        textAlign = TextAlign.Right,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(Orange.copy(alpha = 0.12f), RoundedCornerShape(Dimens.chipRadius))
                            .border(1.dp, Orange.copy(alpha = 0.45f), RoundedCornerShape(Dimens.chipRadius))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("مسودة", style = FaturaType.small, color = Orange, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TypeChip(draft.type.title)
                    Spacer(Modifier.width(6.dp))
                    Text(ltr(formatDate(draft.date)), style = FaturaType.bodyMd, color = Muted)
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(formatMoneyUi(draft.total, draft.money), style = FaturaType.titleLg, maxLines = 1)
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .align(Alignment.End)
                    .widthIn(min = 168.dp)
                    .background(Surface, RoundedCornerShape(Dimens.cardRadius))
                    .border(1.dp, Line, RoundedCornerShape(Dimens.cardRadius))
            ) {
                RowAction(text = "حذف المسودة", icon = Icons.Outlined.DeleteOutline, danger = true, onClick = onDelete)
            }
        }
    }
}

@Composable
private fun RowAction(text: String, icon: ImageVector, danger: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = FaturaType.labelLg,
            color = if (danger) Orange else Navy,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Right
        )
        Spacer(Modifier.width(12.dp))
        Icon(icon, contentDescription = null, tint = if (danger) Orange else Muted, modifier = Modifier.size(18.dp))
    }
}

// ----------------------------------------------------------------- settings

@Composable
fun SettingsScreen(
    settings: Settings,
    notes: List<String>,
    onSettings: (Settings) -> Unit,
    onNotes: (List<String>) -> Unit,
    onPickLogo: () -> Unit,
    onOpenBackup: () -> Unit,
    onBack: () -> Unit
) {
    var newNote by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            FaturaTopBar(title = "الإعدادات")
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dimens.gutter)
            ) {
                Spacer(Modifier.height(16.dp))

                // Logo
                FaturaCard {
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        LogoCircle(settings.logoPath, onClick = onPickLogo)
                        Spacer(Modifier.height(12.dp))
                        SmallOutlineButton(
                            text = "تغيير الشعار",
                            onClick = onPickLogo,
                            icon = Icons.Outlined.PhotoCamera
                        )
                    }
                }
                Spacer(Modifier.height(Dimens.cardGap))

                // Business identity
                FaturaCard {
                    FieldLabel("اسم النشاط التجاري")
                    FaturaField(
                        value = settings.businessName,
                        onValueChange = { onSettings(settings.copy(businessName = it)) },
                        placeholder = "اسم المؤسسة",
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    FieldLabel("رقم الهاتف")
                    FaturaField(
                        value = settings.phone,
                        onValueChange = { onSettings(settings.copy(phone = it)) },
                        placeholder = "+961 …",
                        modifier = Modifier.fillMaxWidth(),
                        style = FaturaType.monoMd.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                    )
                }
                Spacer(Modifier.height(Dimens.cardGap))

                // Sound is his to turn off here, and the phone's silent mode still wins over it.
                FaturaCard {
                    Text("الأصوات", style = FaturaType.titleMd, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "نغمة قصيرة عند الحفظ والحذف وفتح ورقة. إذا كان الجوال صامتاً، ما في صوت.",
                        style = FaturaType.bodyMd,
                        color = Muted,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Right
                    )
                    Hairline()
                    SheetSwitch("أصوات اللمس", settings.soundOn) { onSettings(settings.copy(soundOn = it)) }
                    Hairline()
                    SoundTestRow()
                }
                Spacer(Modifier.height(Dimens.cardGap))

                // The printed sheet: three shapes to start from, then every switch on its own.
                FaturaCard {
                    Text("قالب الورقة", style = FaturaType.titleMd, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                    Spacer(Modifier.height(2.dp))
                    Text("اختر شكلاً، ثم بدّل ما تريد طباعته", style = FaturaType.bodyMd, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                    Spacer(Modifier.height(10.dp))
                    SheetTemplate.entries.forEach { template ->
                        val on = settings.sheet.template == template
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(Dimens.chipRadius))
                                .background(if (on) Orange.copy(alpha = 0.10f) else Paper)
                                .border(1.dp, if (on) Orange else Line, RoundedCornerShape(Dimens.chipRadius))
                                // A template sets the switches; the type he chose stays his.
                                .clickable {
                                    onSettings(
                                        settings.copy(
                                            sheet = SheetStyle.of(template).copy(
                                                font = settings.sheet.font,
                                                weight = settings.sheet.weight,
                                                ink = settings.sheet.ink
                                            )
                                        )
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(template.title, style = FaturaType.bodyMd, color = Navy, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                                Text(template.hint, style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                            }
                            if (on) Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = Orange, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Hairline()
                    SheetSwitch("الشريط الملوّن", settings.sheet.band) { onSettings(settings.copy(sheet = settings.sheet.copy(band = it))) }
                    Hairline()
                    PreferenceRow(label = "لون الشريط") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            SheetStyle.BAND_COLORS.forEach { band ->
                                val chosen = settings.sheet.bandColor == band.argb
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(band.argb))
                                        .border(if (chosen) 2.dp else 0.dp, if (chosen) Orange else Color.Transparent, CircleShape)
                                        .clickable { onSettings(settings.copy(sheet = settings.sheet.copy(bandColor = band.argb))) }
                                )
                            }
                        }
                    }
                    Hairline()
                    SheetSwitch("الشعار", settings.sheet.logo) { onSettings(settings.copy(sheet = settings.sheet.copy(logo = it))) }
                    Hairline()
                    SheetSwitch("العنوان والهاتف", settings.sheet.address) { onSettings(settings.copy(sheet = settings.sheet.copy(address = it))) }
                    Hairline()
                    SheetSwitch("صندوق المبلغ المستحق", settings.sheet.amountBox) { onSettings(settings.copy(sheet = settings.sheet.copy(amountBox = it))) }
                    Hairline()
                    SheetSwitch("جدول مسطّر", settings.sheet.ruled) { onSettings(settings.copy(sheet = settings.sheet.copy(ruled = it))) }
                    Hairline()
                    SheetSwitch("المبلغ المدفوع والرصيد", settings.sheet.paidRows) { onSettings(settings.copy(sheet = settings.sheet.copy(paidRows = it))) }
                    Hairline()
                    SheetSwitch("سطر التوقيع", settings.sheet.signature) { onSettings(settings.copy(sheet = settings.sheet.copy(signature = it))) }
                    Hairline()
                    SheetSwitch("سطر الشروط", settings.sheet.terms) { onSettings(settings.copy(sheet = settings.sheet.copy(terms = it))) }
                }
                Spacer(Modifier.height(Dimens.cardGap))

                FaturaCard {
                    FieldLabel("العنوان على الورقة")
                    FaturaField(
                        value = settings.address,
                        onValueChange = { onSettings(settings.copy(address = it)) },
                        placeholder = "الشارع، البلدة",
                        modifier = Modifier.fillMaxWidth(),
                        style = FaturaType.bodyMd
                    )
                    Spacer(Modifier.height(12.dp))
                    FieldLabel("سطر الشروط")
                    FaturaField(
                        value = settings.termsText,
                        onValueChange = { onSettings(settings.copy(termsText = it)) },
                        placeholder = DEFAULT_TERMS,
                        modifier = Modifier.fillMaxWidth(),
                        style = FaturaType.bodyMd
                    )
                }
                Spacer(Modifier.height(Dimens.cardGap))

                // Preferences, one hairline-separated row each.
                FaturaCard(padding = PaddingValues(0.dp)) {
                    PreferenceRow(label = "العملة الافتراضية") {
                        SegmentedControl(
                            options = Money.entries.map { it.label to (settings.defaultMoney == it) },
                            onSelect = { index -> onSettings(settings.copy(defaultMoney = Money.entries[index])) }
                        )
                    }
                    Hairline()
                    DocType.entries.forEach { type ->
                        PreferenceRow(label = "بداية ترقيم " + type.title) {
                            FaturaField(
                                value = (settings.nextNumbers[type] ?: 1).toString(),
                                onValueChange = { text ->
                                    val digits = text.filter { it.isDigit() }.take(6)
                                    val numbers = settings.nextNumbers.toMutableMap()
                                    numbers[type] = digits.toIntOrNull() ?: 1
                                    onSettings(settings.copy(nextNumbers = numbers))
                                },
                                modifier = Modifier.width(104.dp),
                                style = FaturaType.monoMd
                            )
                        }
                        Hairline()
                    }
                    PreferenceRow(label = "حجم ورقة الطباعة") {
                        Text("من شاشة المعاينة", style = FaturaType.bodyMd, color = Muted)
                    }
                }
                Spacer(Modifier.height(Dimens.cardGap))

                // Notes the salesman picks from, managed here.
                FaturaCard {
                    Text("الملاحظات", style = FaturaType.titleMd, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                    Spacer(Modifier.height(6.dp))
                    notes.forEachIndexed { index, note ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(note, style = FaturaType.bodyMd, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                            IconAction(Icons.Outlined.KeyboardArrowUp, "تحريك للأعلى") {
                                if (index > 0) {
                                    val updated = notes.toMutableList()
                                    val moved = updated.removeAt(index)
                                    updated.add(index - 1, moved)
                                    onNotes(updated)
                                }
                            }
                            IconAction(Icons.Outlined.KeyboardArrowDown, "تحريك للأسفل") {
                                if (index < notes.size - 1) {
                                    val updated = notes.toMutableList()
                                    val moved = updated.removeAt(index)
                                    updated.add(index + 1, moved)
                                    onNotes(updated)
                                }
                            }
                            IconAction(Icons.Outlined.DeleteOutline, "حذف الملاحظة") {
                                onNotes(notes.filterIndexed { i, _ -> i != index })
                            }
                        }
                        Hairline()
                    }
                    Spacer(Modifier.height(10.dp))
                    FaturaField(value = newNote, onValueChange = { newNote = it }, placeholder = "ملاحظة جديدة", modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(
                        text = "إضافة ملاحظة",
                        onClick = {
                            if (newNote.isNotBlank()) {
                                onNotes(notes + newNote.trim())
                                newNote = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.Add
                    )
                }
                Spacer(Modifier.height(Dimens.cardGap))

                // About
                FaturaCard {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("حول التطبيق", style = FaturaType.titleMd, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = Muted, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "دفتر الفواتير — يعمل محلياً دون إنترنت",
                            style = FaturaType.bodyMd,
                            color = Muted,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Right
                        )
                        Text("v" + BuildConfig.VERSION_NAME, style = FaturaType.monoSm)
                    }
                }
                Spacer(Modifier.height(Dimens.cardGap))

                // The backup keeps to itself: one label, one row, and its own screen behind it, so
                // nothing else in the app grows a control.
                Text(
                    "النسخ الاحتياطي",
                    style = FaturaType.labelLg,
                    color = Muted,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    textAlign = TextAlign.Right
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Dimens.rowHeight)
                        .background(Surface, RoundedCornerShape(Dimens.cardRadius))
                        .border(1.dp, Line, RoundedCornerShape(Dimens.cardRadius))
                        .clickable { onOpenBackup() }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Cloud, contentDescription = null, tint = Navy, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "النسخ الاحتياطي والاسترجاع",
                            style = FaturaType.titleMd,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Right
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            buildAnnotatedString {
                                append("نسخة يومية على Google Drive الخاص بك، آخر ")
                                withStyle(SpanStyle(fontFamily = FaturaType.monoSm.fontFamily, fontWeight = FaturaType.monoSm.fontWeight)) {
                                    append("7")
                                }
                                append(" نسخ")
                            },
                            style = FaturaType.bodyMd,
                            color = Muted,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Right
                        )
                    }
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = null, tint = Muted, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        style = FaturaType.labelLg,
        color = Muted,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        textAlign = TextAlign.Right
    )
}

/**
 * Plays the clip on the spot, so he can answer "does it make a sound" in one tap instead of waiting
 * for a save. It saves nothing and changes no setting. When something is in the way, it says what.
 */
@Composable
private fun SoundTestRow() {
    var note by remember { mutableStateOf<String?>(null) }
    Column(modifier = Modifier.fillMaxWidth()) {
        PreferenceRow(label = "جرّب الصوت") {
            TextButton(onClick = {
                val why = Sounds.whySilentNow()
                if (why == null) {
                    Sounds.done()
                    val volume = Sounds.streamVolume()
                    note = "انطلق · صوت النظام ${volume.first}/${volume.second}"
                } else {
                    note = why
                }
            }) {
                Text("تشغيل", style = FaturaType.labelLg, color = Orange)
            }
        }
        note?.let {
            Text(
                it,
                style = FaturaType.small,
                color = Muted,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                textAlign = TextAlign.Right
            )
        }
    }
}

@Composable
private fun PreferenceRow(label: String, trailing: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = FaturaType.labelLg, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
        trailing()
    }
}

@Composable
private fun IconAction(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(modifier = Modifier.size(36.dp).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = description, tint = Muted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun LogoCircle(logoPath: String, onClick: () -> Unit) {
    val logo = remember(logoPath) {
        if (logoPath.isBlank()) null else runCatching { BitmapFactory.decodeFile(logoPath) }.getOrNull()
    }
    Box(
        modifier = Modifier
            .size(88.dp)
            .drawBehind {
                drawCircle(
                    color = Muted.copy(alpha = 0.55f),
                    radius = size.minDimension / 2f - 1.dp.toPx(),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                )
            }
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (logo != null) {
            Image(
                painter = BitmapPainter(logo.asImageBitmap()),
                contentDescription = "الشعار",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(88.dp).clip(CircleShape)
            )
        } else {
            Icon(Icons.Outlined.Storefront, contentDescription = null, tint = Muted, modifier = Modifier.size(34.dp))
        }
    }
}

// ------------------------------------------------------------------ helpers

@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.rowHeight)
            .background(Surface, RoundedCornerShape(Dimens.fieldRadius))
            .border(1.dp, Line, RoundedCornerShape(Dimens.fieldRadius))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = Muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, style = FaturaType.bodyMd, color = Muted, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = FaturaType.bodyMd.copy(color = Navy, textAlign = TextAlign.Right),
                cursorBrush = SolidColor(Orange),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** One switch on the printed sheet: a label, and the switch that turns it on or off. */
@Composable
private fun SheetSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    PreferenceRow(label = label) {
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Orange, uncheckedTrackColor = Line)
        )
    }
}
