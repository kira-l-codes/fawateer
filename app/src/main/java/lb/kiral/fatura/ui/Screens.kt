package lb.kiral.fatura.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lb.kiral.fatura.BuildConfig
import lb.kiral.fatura.Customer
import lb.kiral.fatura.DocType
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.Money
import lb.kiral.fatura.PaperSize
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
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onSavePdf: () -> Unit,
    savedPdf: android.net.Uri?,
    onOpenSavedPdf: () -> Unit,
    onBack: () -> Unit
) {
    var askAboutEmpty by remember { mutableStateOf(false) }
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
            // Which of the three documents this sheet is, the same three the builder switches between.
            DocTypeChips(selected = invoice.type)

            // The whole page has to be visible above the buttons: a preview you have to scroll to see
            // the total is not a preview. The sheet is laid out at full width and scaled down only
            // when it is taller than the room it has.
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.gutter, vertical = 12.dp)
            ) {
                val room = constraints.maxHeight.toFloat()
                var sheet by remember { mutableStateOf(0f) }
                val fit = if (sheet > 0 && sheet > room) room / sheet else 1f
                // A plain column places its child at the top-left corner, so the sheet starts where
                // the page starts. A Box centred the overflowing child and the header fell outside
                // the clip. The scale is taken about that same top-left corner, so the top of the
                // page never moves and only the height shrinks.
                Column(modifier = Modifier.fillMaxSize().clipToBounds()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            // Measured without the box's height limit, so the factor is the sheet's real
                            // height against the room it has. Inside the limit it would always report
                            // the room and the factor would always come out 1.
                            // Top, not the default centre: a centred child that is taller than the
                            // box is shifted up, which is what cut the header off the sheet.
                            .wrapContentHeight(align = Alignment.Top, unbounded = true)
                            .onSizeChanged { sheet = it.height.toFloat() }
                            .graphicsLayer {
                                scaleX = fit
                                scaleY = fit
                                transformOrigin = TransformOrigin(0f, 0f)
                            }
                    ) {
                        InvoicePage(invoice = invoice, settings = settings, paper = paper)
                        SerratedEdge(color = Surface)
                    }
                }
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
    }
}

@Composable
private fun InvoicePage(invoice: Invoice, settings: Settings, paper: PaperSize) {
    val compact = paper == PaperSize.RECEIPT_80
    val pageShape = RoundedCornerShape(Dimens.cardRadius)
    Column(
        modifier = Modifier
            .fillMaxWidth(if (compact) 0.82f else 1f)
            .clip(pageShape)
            .background(Surface)
            .padding(if (compact) 12.dp else 16.dp)
    ) {
        // The band prints the document's own word, so a quote never passes for an invoice.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Dimens.chipRadius))
                .background(Navy)
                .padding(vertical = if (compact) 8.dp else 11.dp)
        ) {
            Text(
                invoice.type.title,
                style = if (compact) FaturaType.titleMd else FaturaType.headlineMd,
                color = Surface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(12.dp))
        val shopBlock: @Composable (Modifier) -> Unit = { blockModifier ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = blockModifier) {
                val logo = remember(settings.logoPath) {
                    if (settings.logoPath.isBlank()) null
                    else runCatching { BitmapFactory.decodeFile(settings.logoPath) }.getOrNull()
                }
                val logoSize = if (compact) 30.dp else 40.dp
                if (logo != null) {
                    Image(
                        painter = BitmapPainter(logo.asImageBitmap()),
                        contentDescription = "الشعار",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(logoSize).clip(RoundedCornerShape(Dimens.chipRadius))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(logoSize)
                            .drawBehind {
                                drawCircle(
                                    color = Muted.copy(alpha = 0.55f),
                                    radius = size.minDimension / 2f - 1.dp.toPx(),
                                    style = Stroke(
                                        width = 1.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                                    )
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Storefront,
                            contentDescription = null,
                            tint = Muted,
                            modifier = Modifier.size(if (compact) 15.dp else 18.dp)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        settings.businessName.ifBlank { invoice.type.title },
                        style = if (compact) FaturaType.titleMd else FaturaType.titleLg,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (settings.phone.isNotBlank()) {
                        // One line, always. A shop phone split mid-number is the first thing a
                        // customer notices, so it shrinks rather than wraps.
                        Text(
                            ltr(settings.phone),
                            style = FaturaType.small,
                            color = Muted,
                            textAlign = TextAlign.Right,
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible
                        )
                    }
                }
            }
        }
        val detailTable: @Composable (Modifier) -> Unit = { tableModifier ->
            Column(modifier = tableModifier.border(1.dp, Line, RoundedCornerShape(Dimens.chipRadius))) {
                    SheetDetailRow(invoice.type.numberLabel, ltr(invoice.number.toString().padStart(4, '0')), compact)
                    Hairline()
                    SheetDetailRow("التاريخ", ltr(formatDate(invoice.date)), compact)
                    Hairline()
                    // The same number as the total below it, on every document.
                    SheetDetailRow("المبلغ المستحق", formatMoneyUi(invoice.total, invoice.money), compact)
            }
        }
        // On the 80mm receipt the shop block and the details table cannot share one line without
        // cutting the shop's own name or «المبلغ المستحق», so there the table sits under the shop.
        if (compact) {
            Column {
                shopBlock(Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                detailTable(Modifier.fillMaxWidth())
            }
        } else {
            Row(verticalAlignment = Alignment.Top) {
                shopBlock(Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                detailTable(Modifier.width(184.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Hairline()
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Subtle, RoundedCornerShape(Dimens.fieldRadius))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text("الزبون", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
            Text(
                invoice.customer.name.ifBlank { "بلا زبون" },
                style = FaturaType.titleMd,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Right
            )
            if (invoice.customer.phone.isNotBlank()) {
                Text(
                    ltr(invoice.customer.phone),
                    style = FaturaType.bodyMd,
                    color = Muted,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Right
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        if (compact) {
            invoice.items.forEach { item ->
                Text(item.name, style = FaturaType.bodyMd, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    Text(
                        ltr(item.qty.toString()) + " × " + formatMoneyUi(item.unitPrice, invoice.money),
                        style = FaturaType.bodyMd,
                        color = Muted,
                        modifier = Modifier.weight(1f)
                    )
                    Text(formatMoneyUi(item.total, invoice.money), style = FaturaType.bodyMd)
                }
                Hairline()
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("الصنف", style = FaturaType.labelLg, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                Text("الكمية", style = FaturaType.labelLg, color = Muted, modifier = Modifier.width(48.dp), textAlign = TextAlign.Right)
                Text("السعر", style = FaturaType.labelLg, color = Muted, modifier = Modifier.width(74.dp), textAlign = TextAlign.Right)
                Text("الإجمالي", style = FaturaType.labelLg, color = Muted, modifier = Modifier.width(80.dp), textAlign = TextAlign.Right)
            }
            Spacer(Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(Navy))
            invoice.items.forEach { item ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, style = FaturaType.titleMd, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                    Text(ltr(item.qty.toString()), style = FaturaType.bodyMd, modifier = Modifier.width(48.dp), textAlign = TextAlign.Right)
                    Text(formatMoneyUi(item.unitPrice, invoice.money), style = FaturaType.bodyMd, color = Muted, modifier = Modifier.width(74.dp), textAlign = TextAlign.Right)
                    Text(formatMoneyUi(item.total, invoice.money), style = FaturaType.bodyMd, modifier = Modifier.width(80.dp), textAlign = TextAlign.Right)
                }
                Hairline()
            }
        }

        Spacer(Modifier.height(12.dp))
        LabelValueRow("المجموع", formatMoneyUi(invoice.subtotal, invoice.money), valueStyle = FaturaType.bodyMd)
        if (invoice.discount > 0.0) {
            Spacer(Modifier.height(4.dp))
            LabelValueRow("خصم", "- " + formatMoneyUi(invoice.discount, invoice.money), valueStyle = FaturaType.bodyMd)
        }
        Spacer(Modifier.height(10.dp))
        Hairline()
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("الإجمالي", style = FaturaType.titleLg, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
            Text(formatMoneyUi(invoice.total, invoice.money), style = FaturaType.headlineLg, color = Orange)
        }
        if (invoice.note.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                invoice.note,
                style = FaturaType.bodyMd,
                color = Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        // The design ends the sheet with this line, and the PDF carries the same words, unless the
        // note already says it.
        if (InvoicePdf.needsFooter(invoice.note)) {
            Spacer(Modifier.height(14.dp))
            Text(
                InvoicePdf.FOOTER,
                style = FaturaType.small,
                color = Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SheetDetailRow(label: String, value: String, compact: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = if (compact) 4.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = FaturaType.small, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right, maxLines = 1)
        Spacer(Modifier.width(2.dp))
        Text(value, style = FaturaType.monoSm, color = Navy, maxLines = 1)
    }
}

@Composable
private fun DocTypeChips(selected: DocType) {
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
                TextButton(onClick = { onDelete(doomed); confirmDelete = null }) {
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
    onOpen: (Invoice) -> Unit,
    onEdit: (Invoice) -> Unit,
    onDelete: (Invoice) -> Unit,
    onNew: () -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    // The row whose actions are showing, by id, so it stays put while the list is redrawn.
    var actionsFor by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<Invoice?>(null) }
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

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            FaturaTopBar(title = "الفواتير")
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dimens.gutter)) {
                Spacer(Modifier.height(16.dp))
                SearchField(value = query, onValueChange = { query = it }, placeholder = "ابحث برقم الفاتورة أو اسم الزبون")
                Spacer(Modifier.height(12.dp))

                if (invoices.isEmpty()) {
                    Text(
                        "ما في فواتير بعد",
                        style = FaturaType.bodyMd,
                        color = Muted,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        textAlign = TextAlign.Center
                    )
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
