package lb.kiral.fatura.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lb.kiral.fatura.Customer
import lb.kiral.fatura.DocType
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.Money
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.formatDate
import lb.kiral.fatura.formatMoney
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
    onSave: () -> Unit,
    onBack: () -> Unit
) {
    var askAboutEmpty by remember { mutableStateOf(false) }
    val hasNothingInIt = invoice.items.none { item ->
        item.name.isNotBlank() || item.unitPrice > 0.0 || item.qty > 1
    }

    if (askAboutEmpty) {
        AlertDialog(
            onDismissRequest = { askAboutEmpty = false },
            title = { Text("الفاتورة بلا أصناف") },
            text = { Text("ما في ولا صنف بالفاتورة. بتحب تحفظها مع هيك؟") },
            confirmButton = {
                TextButton(onClick = { askAboutEmpty = false; onSave() }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { askAboutEmpty = false }) { Text("رجوع") }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopBarPublic("معاينة ${invoice.type.title}", onBack = onBack)

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(if (paper == PaperSize.A4) 1f else 0.78f),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(modifier = Modifier.padding(if (paper == PaperSize.A4) 18.dp else 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    settings.businessName.ifBlank { invoice.type.title },
                                    fontSize = if (paper == PaperSize.A4) 17.sp else 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Navy,
                                    textAlign = TextAlign.Right,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (settings.phone.isNotBlank()) {
                                    Text(
                                        ltr(settings.phone),
                                        color = Muted,
                                        fontSize = 10.sp,
                                        textAlign = TextAlign.Right,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            val logo = remember(settings.logoPath) {
                                if (settings.logoPath.isBlank()) null
                                else runCatching { BitmapFactory.decodeFile(settings.logoPath) }.getOrNull()
                            }
                            if (logo != null) {
                                Image(
                                    painter = BitmapPainter(logo.asImageBitmap()),
                                    contentDescription = "الشعار",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.width(if (paper == PaperSize.A4) 46.dp else 30.dp)
                                        .height(if (paper == PaperSize.A4) 46.dp else 30.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(invoice.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Navy)
                                Text(formatDate(invoice.date), fontSize = 10.sp, color = Muted)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Line))
                        Spacer(Modifier.height(10.dp))

                        Text("الزبون", fontSize = 9.sp, color = Muted)
                        Text(
                            invoice.customer.name.ifBlank { "بلا زبون" },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Navy
                        )
                        if (invoice.customer.phone.isNotBlank()) {
                            Text(invoice.customer.phone, fontSize = 10.sp, color = Muted)
                        }
                        Spacer(Modifier.height(12.dp))

                        if (paper == PaperSize.RECEIPT_80) {
                            // A receipt column is too narrow for four columns, so each item is stacked.
                            invoice.items.forEach { item ->
                                Text(item.name, fontSize = 11.sp, color = Navy, modifier = Modifier.fillMaxWidth())
                                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                                    Text(
                                        item.qty.toString() + " × " + formatMoneyUi(item.unitPrice, invoice.money),
                                        fontSize = 10.sp,
                                        color = Muted,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(formatMoneyUi(item.total, invoice.money), fontSize = 11.sp, color = Navy)
                                }
                                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Line))
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text("الصنف", fontSize = 10.sp, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                                Text("الكمية", fontSize = 10.sp, color = Muted, modifier = Modifier.width(46.dp), textAlign = TextAlign.Right)
                                Text("السعر", fontSize = 10.sp, color = Muted, modifier = Modifier.width(70.dp), textAlign = TextAlign.Right)
                                Text("الإجمالي", fontSize = 10.sp, color = Muted, modifier = Modifier.width(74.dp), textAlign = TextAlign.Right)
                            }
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Line))
                            invoice.items.forEach { item ->
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                    Text(item.name, fontSize = 11.sp, color = Navy, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                                    Text(item.qty.toString(), fontSize = 11.sp, color = Navy, modifier = Modifier.width(46.dp), textAlign = TextAlign.Right)
                                    Text(formatMoneyUi(item.unitPrice, invoice.money), fontSize = 10.sp, color = Muted, modifier = Modifier.width(70.dp), textAlign = TextAlign.Right)
                                    Text(formatMoneyUi(item.total, invoice.money), fontSize = 11.sp, color = Navy, modifier = Modifier.width(74.dp), textAlign = TextAlign.Right)
                                }
                                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Line))
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text("المجموع", fontSize = 11.sp, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                            Text(formatMoneyUi(invoice.subtotal, invoice.money), fontSize = 11.sp, color = Navy, textAlign = TextAlign.Left, modifier = Modifier.width(86.dp))
                        }
                        if (invoice.discount > 0.0) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text("خصم", fontSize = 11.sp, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                                Text("- " + formatMoneyUi(invoice.discount, invoice.money), fontSize = 11.sp, color = Muted, textAlign = TextAlign.Left, modifier = Modifier.width(86.dp))
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Text("الإجمالي", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.weight(1f), textAlign = TextAlign.Right)
                            Text(formatMoneyUi(invoice.total, invoice.money), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Orange, textAlign = TextAlign.Left, modifier = Modifier.width(86.dp))
                        }
                        if (invoice.note.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(invoice.note, fontSize = 9.5.sp, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("الورق", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp))
                    PaperSize.entries.forEach { option ->
                        ChipPublic(option.label, paper == option) { onPaperChange(option) }
                        Spacer(Modifier.width(8.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Column(modifier = Modifier.fillMaxWidth().background(Color.White).padding(16.dp)) {
                Button(
                    onClick = onShare,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Orange)
                ) { Text("مشاركة PDF", fontSize = 16.sp) }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onPrint,
                        modifier = Modifier.weight(1f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)
                    ) { Text("طباعة") }
                    Button(
                        onClick = { if (hasNothingInIt) askAboutEmpty = true else onSave() },
                        modifier = Modifier.weight(1f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = Color.White)
                    ) { Text("حفظ") }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- customers

@Composable
fun CustomersScreen(
    customers: List<Customer>,
    onPick: (Customer) -> Unit,
    onAdd: (Customer) -> Unit,
    onDelete: (Customer) -> Unit,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopBarPublic("اختيار زبون", onBack = onBack)
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("بحث بالاسم أو الرقم") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                customers
                    .filter { it.name.contains(query, true) || it.phone.contains(query) }
                    .forEach { customer ->
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f).clickable { onPick(customer) }
                                ) {
                                    Text(customer.name, fontSize = 16.sp, color = Navy, fontWeight = FontWeight.Medium)
                                    if (customer.phone.isNotBlank()) {
                                        Text(ltr(customer.phone), fontSize = 13.sp, color = Muted)
                                    }
                                }
                                Text(
                                    "حذف",
                                    fontSize = 13.sp,
                                    color = Muted,
                                    modifier = Modifier.clickable { onDelete(customer) }.padding(6.dp)
                                )
                            }
                        }
                    }
                Spacer(Modifier.height(16.dp))
                Text("زبون جديد", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Navy)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("الاسم") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    singleLine = true,
                    placeholder = { Text("رقم الهاتف") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onAdd(Customer(name.trim(), phone.trim()))
                            name = ""
                            phone = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Navy)
                ) { Text("حفظ الزبون") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// ----------------------------------------------------------------- invoices

@Composable
fun InvoicesScreen(
    invoices: List<Invoice>,
    onOpen: (Invoice) -> Unit,
    onNew: () -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    val grouped = invoices
        .filter {
            it.customer.name.contains(query, true) ||
                it.number.toString().contains(query) ||
                it.items.any { item -> item.name.contains(query, true) }
        }
        .groupBy { SimpleDateFormat("MM/yyyy", Locale.US).format(Date(it.date)) }

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .border(1.dp, Line, CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) { Text("→", fontSize = 17.sp, color = Navy) }
                Spacer(Modifier.width(10.dp))
                // Natural width, so a narrow screen can never squeeze the title into a clip.
                Text(
                    "الفواتير",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Navy,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "الإعدادات",
                    tint = Navy,
                    modifier = Modifier.size(22.dp).clickable { onSettings() }
                )
            }
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("بحث") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                if (invoices.isEmpty()) {
                    Text("ما في فواتير بعد", color = Muted, fontSize = 15.sp, modifier = Modifier.padding(vertical = 24.dp))
                }
                grouped.forEach { (month, monthInvoices) ->
                    Text(month, fontSize = 13.sp, color = Muted, modifier = Modifier.padding(vertical = 8.dp))
                    monthInvoices.forEach { invoice ->
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { onOpen(invoice) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(invoice.customer.name.ifBlank { "بلا زبون" }, fontSize = 15.sp, color = Navy)
                                    Text(
                                        "${invoice.type.title} رقم ${invoice.number.toString().padStart(4, '0')} · ${formatDate(invoice.date)}",
                                        fontSize = 12.sp,
                                        color = Muted
                                    )
                                }
                                Text(formatMoneyUi(invoice.total, invoice.money), fontSize = 15.sp, color = Navy, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            Column(modifier = Modifier.fillMaxWidth().background(Color.White).padding(16.dp)) {
                Button(
                    onClick = onNew,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Orange)
                ) { Text("فاتورة جديدة", fontSize = 16.sp) }
            }
        }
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
    var business by remember { mutableStateOf(settings.businessName) }
    var phone by remember { mutableStateOf(settings.phone) }
    var newNote by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopBarPublic("الإعدادات", onBack = onBack)
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = business,
                    onValueChange = { business = it; onSettings(settings.copy(businessName = it)) },
                    singleLine = true,
                    placeholder = { Text("اسم المؤسسة") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; onSettings(settings.copy(phone = it)) },
                    singleLine = true,
                    placeholder = { Text("رقم الهاتف") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onPickLogo,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)
                ) { Text(if (settings.logoPath.isBlank()) "اختيار الشعار" else "تغيير الشعار") }
                Spacer(Modifier.height(10.dp))

                Text("العملة الافتراضية", fontSize = 14.sp, color = Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Money.entries.forEach { money ->
                        ChipPublic(money.label, settings.defaultMoney == money) {
                            onSettings(settings.copy(defaultMoney = money))
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))

                Text("أرقام المستندات", fontSize = 14.sp, color = Muted)
                DocType.entries.forEach { type ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(type.title, color = Navy, modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            value = (settings.nextNumbers[type] ?: 1).toString(),
                            onValueChange = { text ->
                                val digits = text.filter { it.isDigit() }.take(6)
                                val numbers = settings.nextNumbers.toMutableMap()
                                numbers[type] = digits.toIntOrNull() ?: 1
                                onSettings(settings.copy(nextNumbers = numbers))
                            },
                            singleLine = true,
                            modifier = Modifier.width(110.dp)
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))

                Text("الملاحظات", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Navy)
                Spacer(Modifier.height(8.dp))
                notes.forEachIndexed { index, note ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(note, fontSize = 13.sp, color = Navy, modifier = Modifier.weight(1f))
                            Text(
                                "↑",
                                fontSize = 15.sp,
                                color = Navy,
                                modifier = Modifier.clickable {
                                    if (index > 0) {
                                        val updated = notes.toMutableList()
                                        val moved = updated.removeAt(index)
                                        updated.add(index - 1, moved)
                                        onNotes(updated)
                                    }
                                }.padding(6.dp)
                            )
                            Text(
                                "↓",
                                fontSize = 15.sp,
                                color = Navy,
                                modifier = Modifier.clickable {
                                    if (index < notes.size - 1) {
                                        val updated = notes.toMutableList()
                                        val moved = updated.removeAt(index)
                                        updated.add(index + 1, moved)
                                        onNotes(updated)
                                    }
                                }.padding(6.dp)
                            )
                            Text(
                                "حذف",
                                fontSize = 12.sp,
                                color = Muted,
                                modifier = Modifier.clickable { onNotes(notes.filterIndexed { i, _ -> i != index }) }.padding(6.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = newNote,
                    onValueChange = { newNote = it },
                    placeholder = { Text("ملاحظة جديدة") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (newNote.isNotBlank()) {
                            onNotes(notes + newNote.trim())
                            newNote = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Navy)
                ) { Text("إضافة ملاحظة") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// ------------------------------------------------------------------ helpers

@Composable
private fun TopBarPublic(title: String, onBack: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = Navy, modifier = Modifier.weight(1f))
        if (onBack != null) {
            Text("رجوع", color = Orange, fontSize = 15.sp, modifier = Modifier.clickable { onBack() }.padding(6.dp))
        }
    }
}

@Composable
private fun ChipPublic(label: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Navy else Color.White,
            contentColor = if (selected) Color.White else Navy
        )
    ) {
        Text(label, fontSize = 13.sp)
    }
}
