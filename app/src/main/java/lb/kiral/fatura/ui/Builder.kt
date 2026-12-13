package lb.kiral.fatura.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lb.kiral.fatura.DocType
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.LineItem
import lb.kiral.fatura.Money
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.formatDate
import lb.kiral.fatura.formatMoneyUi
import lb.kiral.fatura.ltr

/**
 * The invoice builder, laid out like the approved design: a back arrow and title with the currency
 * switch on one line, a compact type switch, the customer row with its bordered picker button,
 * one card per item with a quantity stepper and an editable unit price, and a compact totals bar.
 */
@Composable
fun BuilderScreen(
    draft: Invoice,
    settings: Settings,
    notes: List<String>,
    onDraftChange: (Invoice) -> Unit,
    onPickCustomer: () -> Unit,
    onOpenInvoices: () -> Unit,
    onOpenSettings: () -> Unit,
    onPreview: () -> Unit
) {
    var showNotes by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: back, title, currency switch.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(38.dp).border(1.dp, Line, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("→", fontSize = 17.sp, color = Navy, modifier = Modifier.clickable { onOpenInvoices() })
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    draft.type.title + " جديدة",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Navy,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Money.entries.forEach { money ->
                        SmallToggle(money.label, draft.money == money) { onDraftChange(draft.copy(money = money)) }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)
            ) {
                // Type switch: three compact chips on one line.
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    DocType.entries.forEach { type ->
                        SmallToggle(type.title, draft.type == type) {
                            onDraftChange(draft.copy(type = type, number = settings.nextNumbers[type] ?: 1))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))

                // Invoice number
                PanelCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("رقم ${draft.type.title}", color = Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            value = draft.number.toString().padStart(4, '0'),
                            onValueChange = { text ->
                                val digits = text.filter { it.isDigit() }.take(6)
                                onDraftChange(draft.copy(number = digits.toIntOrNull() ?: 1))
                            },
                            singleLine = true,
                            modifier = Modifier.width(112.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                // Customer row: avatar, name and phone, bordered picker button.
                PanelCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(40.dp).background(Paper, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                draft.customer.name.trim().take(1).ifBlank { "؟" },
                                color = Navy,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                draft.customer.name.ifBlank { "بلا زبون" },
                                fontSize = 16.sp,
                                color = Navy,
                                fontWeight = FontWeight.Medium
                            )
                            if (draft.customer.phone.isNotBlank()) {
                                Text(ltr(draft.customer.phone), color = Muted, fontSize = 12.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .border(1.dp, Line, RoundedCornerShape(10.dp))
                                .clickable { onPickCustomer() }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("اختيار زبون", color = Navy, fontSize = 13.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))

                // Date and note
                PanelCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("التاريخ", color = Muted, fontSize = 13.sp)
                        Text(ltr(formatDate(draft.date)), color = Navy, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp))
                        Spacer(Modifier.weight(1f))
                        Text(
                            if (draft.note.isBlank()) "بلا ملاحظة" else "ملاحظة",
                            color = if (draft.note.isBlank()) Muted else Orange,
                            fontSize = 12.sp,
                            modifier = Modifier.clickable { showNotes = true }.padding(4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("الأصناف", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Navy)
                    Spacer(Modifier.width(6.dp))
                    Text("${draft.items.size}", fontSize = 12.sp, color = Muted)
                }
                Spacer(Modifier.height(6.dp))

                draft.items.forEachIndexed { index, item ->
                    ItemCard(
                        item = item,
                        money = draft.money,
                        onName = { name ->
                            val items = draft.items.toMutableList()
                            items[index] = item.copy(name = name)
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

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White, RoundedCornerShape(12.dp))
                        .border(1.dp, Line, RoundedCornerShape(12.dp))
                        .clickable { onDraftChange(draft.copy(items = draft.items + LineItem())) }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("إضافة صنف", color = Navy, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                // Room so the last card clears the pinned totals bar when the list is scrolled to the end.
                Spacer(Modifier.height(72.dp))
            }

            // Compact pinned totals bar.
            Column(modifier = Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 14.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("المجموع", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(formatMoneyUi(draft.subtotal, draft.money), color = Navy, fontSize = 13.sp)
                    Spacer(Modifier.width(12.dp))
                    Text("خصم", color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .width(66.dp)
                            .height(34.dp)
                            .border(1.dp, Line, RoundedCornerShape(8.dp))
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicTextField(
                            value = if (draft.discount == 0.0) "" else draft.discount.toString(),
                            onValueChange = { text ->
                                onDraftChange(draft.copy(discount = text.toDoubleOrNull() ?: 0.0))
                            },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 13.sp, color = Navy, textAlign = TextAlign.Center),
                            decorationBox = { inner ->
                                if (draft.discount == 0.0) {
                                    Text("0", fontSize = 13.sp, color = Muted)
                                } else {
                                    inner()
                                }
                            }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("الإجمالي", color = Navy, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(
                        formatMoneyUi(draft.total, draft.money),
                        color = Orange,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onPreview,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Orange)
                ) { Text("معاينة ${draft.type.title}", fontSize = 15.sp) }
            }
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
private fun SmallToggle(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(if (selected) Navy else Color.White, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = if (selected) Color.White else Navy, fontSize = 13.sp)
    }
}

@Composable
private fun PanelCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { content() }
    }
}

@Composable
private fun ItemCard(
    item: LineItem,
    money: Money,
    onName: (String) -> Unit,
    onQty: (Int) -> Unit,
    onPrice: (Double) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "حذف الصنف",
                    tint = Muted,
                    modifier = Modifier
                        .clickable { onDelete() }
                        .padding(end = 8.dp, top = 6.dp, bottom = 6.dp)
                        .size(20.dp)
                )
                OutlinedTextField(
                    value = item.name,
                    onValueChange = onName,
                    singleLine = true,
                    placeholder = { Text("اسم الصنف", fontSize = 13.sp) },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    formatMoneyUi(item.total, money),
                    fontSize = 15.sp,
                    color = Navy,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                // Left to right like the approved design: minus, the quantity, plus.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .border(1.dp, Line, CircleShape)
                            .clickable { onQty(item.qty - 1) },
                        contentAlignment = Alignment.Center
                    ) { Text("−", fontSize = 16.sp, color = Navy) }
                    Text(
                        item.qty.toString(),
                        fontSize = 16.sp,
                        color = Navy,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(34.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .border(1.dp, Line, CircleShape)
                            .clickable { onQty(item.qty + 1) },
                        contentAlignment = Alignment.Center
                    ) { Text("+", fontSize = 16.sp, color = Navy) }
                }
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = if (item.unitPrice == 0.0) "" else item.unitPrice.toString(),
                    onValueChange = { text -> onPrice(text.toDoubleOrNull() ?: 0.0) },
                    singleLine = true,
                    prefix = {
                        Text(if (money == Money.USD) "$" else "ل.ل", fontSize = 12.sp, color = Muted)
                    },
                    modifier = Modifier.width(104.dp)
                )
            }
        }
    }
}

@Composable
private fun NotePickerDialog(
    notes: List<String>,
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("الملاحظة") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "بلا ملاحظة",
                    color = if (selected.isBlank()) Orange else Navy,
                    modifier = Modifier.fillMaxWidth().clickable { onPick("") }.padding(vertical = 10.dp)
                )
                notes.forEach { note ->
                    Text(
                        note,
                        color = if (note == selected) Orange else Navy,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(note) }.padding(vertical = 10.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}
