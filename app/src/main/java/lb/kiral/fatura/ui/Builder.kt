package lb.kiral.fatura.ui

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import lb.kiral.fatura.DocType
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.LineItem
import lb.kiral.fatura.Money
import lb.kiral.fatura.localDayStart
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.formatDate
import lb.kiral.fatura.formatMoneyUi
import lb.kiral.fatura.ltr

/** «فاتورة جديدة» / «عرض سعر جديد» / «إيصال استلام جديد», from the document type's own title. */
internal fun newDocumentTitle(type: DocType): String =
    type.title + if (type.title.trim().endsWith("ة")) " جديدة" else " جديد"

/** «معاينة الفاتورة» for an invoice, and the type's own name for the other two. */
internal fun previewTitle(type: DocType): String =
    if (type.title.trim().endsWith("ة")) "معاينة ال" + type.title else "معاينة " + type.title

@Composable
fun BuilderScreen(
    draft: Invoice,
    settings: Settings,
    notes: List<String>,
    onDraftChange: (Invoice) -> Unit,
    onPickCustomer: () -> Unit,
    onOpenInvoices: () -> Unit,
    onOpenProducts: () -> Unit,
    onOpenSettings: () -> Unit,
    onPreview: () -> Unit
) {
    var showNotes by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }

    // imePadding keeps the keyboard from covering the form: the sheet shrinks to what is left above
    // it and the focused field scrolls itself into that space.
    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            FaturaTopBar(
                title = newDocumentTitle(draft.type),
                onBack = onOpenInvoices,
                trailing = {
                    SegmentedControl(
                        options = Money.entries.map { it.label to (draft.money == it) },
                        onSelect = { index -> onDraftChange(draft.copy(money = Money.entries[index])) }
                    )
                }
            )

            Box(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.gutter)
                    .padding(bottom = 10.dp)
            ) {
                Spacer(Modifier.height(16.dp))

                // Document type: three segments in the same language as the currency switch.
                SegmentedControl(
                    options = DocType.entries.map { it.title to (draft.type == it) },
                    onSelect = { index ->
                        val type = DocType.entries[index]
                        onDraftChange(draft.copy(type = type, number = settings.nextNumbers[type] ?: 1))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(Dimens.cardGap))

                FaturaCard(padding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("رقم الفاتورة", style = FaturaType.labelLg, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                        // Comes straight from the running number in settings, so it cannot jump.
                        Text(ltr(draft.number.toString().padStart(4, '0')), style = FaturaType.monoMd)
                    }
                }
                Spacer(Modifier.height(Dimens.cardGap))

                // An invoice with no line that says anything yet is "empty": the default draft holds
                // one blank line, so counting items is not the test.
                val nothingToBill = draft.items.none { it.name.isNotBlank() || it.unitPrice > 0.0 }
                if (nothingToBill) {
                    // The one control the app cannot hide: an empty invoice shows, without scrolling,
                    // how to put a line into it.
                    FaturaCard {
                        Text("البنود", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "ما في ولا صنف بعد.",
                            style = FaturaType.bodyMd,
                            color = Muted,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Right
                        )
                        Spacer(Modifier.height(10.dp))
                        SecondaryButton(
                            text = "إضافة أول صنف",
                            // Replaces the blank line the draft starts with, so an empty invoice does
                            // not end up with a stray empty row under the first real one.
                            onClick = {
                                val kept = draft.items.filter { it.name.isNotBlank() || it.unitPrice > 0.0 }
                                onDraftChange(draft.copy(items = kept + LineItem()))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            icon = Icons.Outlined.Add
                        )
                    }
                    Spacer(Modifier.height(Dimens.cardGap))
                }

                FaturaCard {
                    Text("الزبون", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Avatar(draft.customer.name.trim().take(1).ifBlank { "؟" })
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                draft.customer.name.ifBlank { "بلا زبون" },
                                style = FaturaType.titleMd,
                                textAlign = TextAlign.Right,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (draft.customer.phone.isNotBlank()) {
                                Text(
                                    ltr(draft.customer.phone),
                                    style = FaturaType.bodyMd,
                                    color = Muted,
                                    textAlign = TextAlign.Right,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        SmallOutlineButton(text = "اختيار زبون", onClick = onPickCustomer)
                    }
                }
                Spacer(Modifier.height(Dimens.cardGap))

                FaturaCard {
                    // The date is his to set: a new invoice no longer starts on today and stays there.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { showDate = true }
                    ) {
                        Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = Muted, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("التاريخ", style = FaturaType.labelLg, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                        Text(ltr(formatDate(draft.date)), style = FaturaType.titleMd)
                    }
                    Spacer(Modifier.height(10.dp))
                    Hairline()
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { showNotes = true }
                    ) {
                        Text("الملاحظة", style = FaturaType.labelLg, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                        Text(
                            if (draft.note.isBlank()) "بلا ملاحظة" else draft.note,
                            style = FaturaType.bodyMd,
                            color = if (draft.note.isBlank()) Muted else Navy,
                            maxLines = 1
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = Muted, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("الأصناف", style = FaturaType.titleMd, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                    Text("${draft.items.size} أصناف", style = FaturaType.bodyMd, color = Muted)
                }
                Spacer(Modifier.height(8.dp))

                draft.items.forEachIndexed { index, item ->
                    ItemCard(
                        item = item,
                        money = draft.money,
                        onName = { name ->
                            val items = draft.items.toMutableList()
                            items[index] = item.copy(name = name)
                            onDraftChange(draft.copy(items = items))
                        },
                        onDesc = { description ->
                            val items = draft.items.toMutableList()
                            items[index] = item.copy(desc = description)
                            onDraftChange(draft.copy(items = items))
                        },
                        onQty = { qty ->
                            val items = draft.items.toMutableList()
                            items[index] = item.copy(qty = qty.coerceAtLeast(1))
                            onDraftChange(draft.copy(items = items))
                        },
                        onPrice = { price ->
                            val items = draft.items.toMutableList()
                            items[index] = item.copy(unitPrice = price)
                            onDraftChange(draft.copy(items = items))
                        },
                        onDelete = {
                            onDraftChange(draft.copy(items = draft.items.filterIndexed { i, _ -> i != index }))
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                }

                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    SecondaryButton(
                        text = "إضافة صنف",
                        onClick = { onDraftChange(draft.copy(items = draft.items + LineItem())) },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Outlined.Add
                    )
                    Spacer(Modifier.width(8.dp))
                    // Fills a line from the catalog instead of retyping a name and a price he has
                    // already typed once.
                    SecondaryButton(
                        text = "من المنتجات",
                        onClick = onOpenProducts,
                        modifier = Modifier.weight(1f),
                        icon = Icons.Outlined.Storefront
                    )
                }
                // The form comes to rest above the tear line instead of ending on it: a row flush
                // against the serration reads as a sliced row.
                Spacer(Modifier.height(28.dp))
            }

                // A row that lands at the viewport edge mid-scroll dissolves into the page instead
                // of being sliced by the tear line. Serration and bar height are untouched.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(24.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Paper)))
                )
            }

            TotalsBar(
                draft = draft,
                onDraftChange = onDraftChange,
                onPreview = onPreview,
                showPaid = settings.sheet.paidRows
            )
        }

        if (showDate) {
            InvoiceDateDialog(
                initial = draft.date,
                onPick = { picked -> onDraftChange(draft.copy(date = picked)) },
                onDismiss = { showDate = false }
            )
        }

        if (showNotes) {
            NotePickerDialog(
                notes = notes,
                selected = draft.note,
                onPick = { note ->
                    onDraftChange(draft.copy(note = note))
                    showNotes = false
                },
                onDismiss = { showNotes = false }
            )
        }
    }
}

@Composable
private fun TotalsBar(
    draft: Invoice,
    onDraftChange: (Invoice) -> Unit,
    onPreview: () -> Unit,
    showPaid: Boolean = false
) {
    Column(modifier = Modifier.fillMaxWidth().background(Surface)) {
        SerratedEdge(color = Paper)
        Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("المجموع", style = FaturaType.bodyMd, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                Text(formatMoneyUi(draft.subtotal, draft.money), style = FaturaType.bodyMd)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("خصم", style = FaturaType.bodyMd, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                FaturaField(
                    value = if (draft.discount == 0.0) "" else draft.discount.toString(),
                    onValueChange = { text -> onDraftChange(draft.copy(discount = text.toDoubleOrNull() ?: 0.0)) },
                    placeholder = "0",
                    modifier = Modifier.width(88.dp),
                    style = FaturaType.monoMd,
                    prefix = if (draft.money == Money.USD) "$" else "ل.ل",
                    // The last field in the form: Done closes the keyboard instead of moving on.
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done
                )
            }
            if (showPaid) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("المدفوع", style = FaturaType.bodyMd, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                    FaturaField(
                        value = if (draft.paid == 0.0) "" else draft.paid.toString(),
                        onValueChange = { text -> onDraftChange(draft.copy(paid = text.toDoubleOrNull() ?: 0.0)) },
                        placeholder = "0",
                        modifier = Modifier.width(88.dp),
                        style = FaturaType.monoMd,
                        prefix = if (draft.money == Money.USD) "$" else "ل.ل"
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("الرصيد المستحق", style = FaturaType.bodyMd, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                    Text(formatMoneyUi(draft.balance, draft.money), style = FaturaType.bodyMd)
                }
            }
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("الإجمالي", style = FaturaType.titleLg, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                Text(formatMoneyUi(draft.total, draft.money), style = FaturaType.headlineLg, color = Orange)
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton(text = previewTitle(draft.type), onClick = onPreview)
        }
    }
}

@Composable
private fun ItemCard(
    item: LineItem,
    money: Money,
    onName: (String) -> Unit,
    onQty: (Int) -> Unit,
    onPrice: (Double) -> Unit,
    onDesc: (String) -> Unit,
    onDelete: () -> Unit
) {
    FaturaCard(padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier.size(40.dp).clickable { onDelete() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف الصنف", tint = Muted, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
            FaturaField(
                value = item.name,
                onValueChange = onName,
                placeholder = "اسم الصنف",
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(6.dp))
        FaturaField(
            value = item.desc,
            onValueChange = onDesc,
            placeholder = "الوصف (اختياري)",
            modifier = Modifier.fillMaxWidth(),
            style = FaturaType.bodyMd
        )
        Spacer(Modifier.height(10.dp))
        Hairline()
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            FaturaField(
                value = if (item.unitPrice == 0.0) "" else item.unitPrice.toString(),
                onValueChange = { text -> onPrice(text.toDoubleOrNull() ?: 0.0) },
                placeholder = "0",
                modifier = Modifier.width(92.dp),
                style = FaturaType.monoMd,
                prefix = if (money == Money.USD) "$" else "ل.ل"
            )
            Spacer(Modifier.width(10.dp))
            Stepper(qty = item.qty, onQty = onQty)
            Spacer(Modifier.width(10.dp))
            Text(
                formatMoneyUi(item.total, money),
                style = FaturaType.bodyMd,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Left
            )
        }
    }
}

@Composable
private fun Stepper(qty: Int, onQty: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .height(Dimens.rowHeight)
            .background(Subtle, RoundedCornerShape(Dimens.fieldRadius))
            .border(1.dp, Line, RoundedCornerShape(Dimens.fieldRadius)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        // The design reads plus, quantity, minus from right to left in this layout.
        Box(
            modifier = Modifier.size(width = 40.dp, height = Dimens.rowHeight).clickable { onQty(qty + 1) },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Outlined.Add, contentDescription = "زيادة", tint = Navy, modifier = Modifier.size(18.dp)) }
        Text(qty.toString(), style = FaturaType.titleMd, textAlign = TextAlign.Center, modifier = Modifier.width(24.dp))
        Box(
            modifier = Modifier.size(width = 40.dp, height = Dimens.rowHeight).clickable { onQty(qty - 1) },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Outlined.Remove, contentDescription = "إنقاص", tint = Navy, modifier = Modifier.size(18.dp)) }
    }
}

/**
 * The invoice date, in the app's own language rather than the platform calendar's: Arabic month and
 * weekday names, Latin digits, the same card and the same orange as the rest of the sheet. A day is
 * one tap, and the sheet closes on it.
 */
@Composable
private fun InvoiceDateDialog(initial: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val zone = java.time.ZoneId.systemDefault()
    val selected = remember(initial) { java.time.Instant.ofEpochMilli(initial).atZone(zone).toLocalDate() }
    var month by remember(initial) { mutableStateOf(selected.withDayOfMonth(1)) }
    val today = java.time.LocalDate.now()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        shape = RoundedCornerShape(Dimens.cardRadius),
        title = { Text("تاريخ الفاتورة", style = FaturaType.headlineMd) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        ltr(arabicMonth(month.monthValue) + " " + month.year),
                        style = FaturaType.titleMd,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Right
                    )
                    Box(
                        modifier = Modifier.size(36.dp).clickable { month = month.minusMonths(1) },
                        contentAlignment = Alignment.Center
                    ) { Text("‹", style = FaturaType.headlineMd, color = Navy) }
                    Box(
                        modifier = Modifier.size(36.dp).clickable { month = month.plusMonths(1) },
                        contentAlignment = Alignment.Center
                    ) { Text("›", style = FaturaType.headlineMd, color = Navy) }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    // Sunday first, the way a Lebanese wall calendar reads.
                    listOf("ح", "ن", "ث", "ر", "خ", "ج", "س").forEach { day ->
                        Text(
                            day,
                            style = FaturaType.small,
                            color = Muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                // Sunday-first grid: LocalDate counts Monday as 1, so Sunday lands on offset 0.
                val lead = month.dayOfWeek.value % 7
                val days = month.lengthOfMonth()
                val cells = lead + days
                var day = 1
                repeat((cells + 6) / 7) { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        repeat(7) { column ->
                            val index = week * 7 + column
                            if (index < lead || day > days) {
                                Box(Modifier.weight(1f).height(40.dp))
                            } else {
                                val date = month.withDayOfMonth(day)
                                val isSelected = date == selected
                                val isToday = date == today
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .padding(2.dp)
                                        .background(if (isSelected) Orange else Color.Transparent, CircleShape)
                                        .border(
                                            1.dp,
                                            if (isToday && !isSelected) Orange else Color.Transparent,
                                            CircleShape
                                        )
                                        .clickable {
                                            onPick(date.atStartOfDay(zone).toInstant().toEpochMilli())
                                            onDismiss()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        day.toString(),
                                        style = FaturaType.bodyMd,
                                        color = if (isSelected) Surface else Navy
                                    )
                                }
                                day++
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", style = FaturaType.labelLg, color = Muted)
            }
        }
    )
}

/** Month names the way they are written on a Lebanese invoice, not the platform's. */
private fun arabicMonth(month: Int): String = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
)[month - 1]

@Composable
private fun NotePickerDialog(
    notes: List<String>,
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        shape = RoundedCornerShape(Dimens.cardRadius),
        title = { Text("الملاحظة", style = FaturaType.headlineMd) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                NoteRow("بلا ملاحظة", selected.isBlank()) { onPick("") }
                notes.forEach { note -> NoteRow(note, note == selected) { onPick(note) } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق", style = FaturaType.labelLg, color = Orange) } }
    )
}

@Composable
internal fun NoteRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = FaturaType.titleMd, color = if (selected) Orange else Navy, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
        Box(
            modifier = Modifier
                .size(20.dp)
                .background(if (selected) Orange else Color.Transparent, androidx.compose.foundation.shape.CircleShape)
                .border(1.dp, if (selected) Orange else Line, androidx.compose.foundation.shape.CircleShape)
        )
    }
}
