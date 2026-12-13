package lb.kiral.fatura.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lb.kiral.fatura.Customer
import lb.kiral.fatura.DocType
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.LineItem
import lb.kiral.fatura.Money
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.data.Store
import lb.kiral.fatura.formatDate
import lb.kiral.fatura.formatMoney
import lb.kiral.fatura.formatMoneyUi
import lb.kiral.fatura.ltr
import lb.kiral.fatura.BuildConfig
import lb.kiral.fatura.pdf.PdfActions
import lb.kiral.fatura.update.UpdateCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private enum class Screen { BUILDER, PREVIEW, CUSTOMERS, INVOICES, SETTINGS }

@Composable
fun FaturaApp(store: Store, filesDir: File) {
    val context = LocalContext.current

    var screen by remember { mutableStateOf(Screen.BUILDER) }
    var settings by remember { mutableStateOf(store.loadSettings()) }
    var invoices by remember { mutableStateOf(store.loadInvoices()) }
    var customers by remember { mutableStateOf(store.loadCustomers()) }
    var notes by remember { mutableStateOf(store.loadNotes()) }
    var paper by remember { mutableStateOf(settings.paper) }
    var previewing by remember { mutableStateOf<Invoice?>(null) }
    var draft by remember { mutableStateOf(emptyInvoice(settings)) }
    var update by remember { mutableStateOf<UpdateCheck.Release?>(null) }
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(Unit) {
        val release = withContext(Dispatchers.IO) { UpdateCheck.latest() }
        if (release != null && UpdateCheck.isNewer(release.tag, BuildConfig.VERSION_NAME)) {
            update = release
        }
    }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val target = File(filesDir, "logo.bin")
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
            settings = settings.copy(logoPath = target.absolutePath)
            store.saveSettings(settings)
        }
    }

    fun persistSettings(updated: Settings) {
        settings = updated
        store.saveSettings(updated)
    }

    update?.let { release ->
        AlertDialog(
            onDismissRequest = { update = null },
            title = { Text("في نسخة جديدة ${release.tag}") },
            text = { Text("التحديث بينزّل من صفحة الإصدارات، وما بيمسح بياناتك.") },
            confirmButton = {
                TextButton(onClick = {
                    uriHandler.openUri(release.apkUrl)
                    update = null
                }) { Text("تحميل التحديث") }
            },
            dismissButton = {
                TextButton(onClick = { update = null }) { Text("لاحقاً") }
            }
        )
    }

    when (screen) {
        Screen.BUILDER -> BuilderScreen(
            draft = draft,
            settings = settings,
            notes = notes,
            onDraftChange = { draft = it },
            onPickCustomer = { screen = Screen.CUSTOMERS },
            onOpenInvoices = { screen = Screen.INVOICES },
            onOpenSettings = { screen = Screen.SETTINGS },
            onPreview = {
                previewing = draft
                screen = Screen.PREVIEW
            }
        )

        Screen.PREVIEW -> {
            val invoice = previewing ?: draft
            PreviewScreen(
                invoice = invoice,
                settings = settings,
                paper = paper,
                onPaperChange = { chosen ->
                    paper = chosen
                    persistSettings(settings.copy(paper = chosen))
                },
                onShare = {
                    val file = PdfActions.write(filesDir, invoice, settings, paper)
                    PdfActions.share(context, file)
                },
                onPrint = {
                    val file = PdfActions.write(filesDir, invoice, settings, paper)
                    PdfActions.print(context, file, invoice.label)
                },
                onSave = {
                    val saved = store.saveInvoice(invoice)
                    val numbers = settings.nextNumbers.toMutableMap()
                    numbers[saved.type] = saved.number + 1
                    persistSettings(settings.copy(nextNumbers = numbers))
                    invoices = store.loadInvoices()
                    draft = emptyInvoice(settings.copy(nextNumbers = numbers))
                    previewing = null
                    screen = Screen.INVOICES
                },
                onBack = { screen = Screen.BUILDER }
            )
        }

        Screen.CUSTOMERS -> CustomersScreen(
            customers = customers,
            onPick = { customer ->
                draft = draft.copy(customer = customer)
                screen = Screen.BUILDER
            },
            onAdd = { customer ->
                store.saveCustomer(customer)
                customers = store.loadCustomers()
                draft = draft.copy(customer = customer)
                screen = Screen.BUILDER
            },
            onDelete = { customer ->
                store.deleteCustomer(customer)
                customers = store.loadCustomers()
            },
            onBack = { screen = Screen.BUILDER }
        )

        Screen.INVOICES -> InvoicesScreen(
            invoices = invoices,
            onOpen = { invoice ->
                previewing = invoice
                paper = settings.paper
                screen = Screen.PREVIEW
            },
            onNew = {
                draft = emptyInvoice(settings)
                screen = Screen.BUILDER
            },
            onBack = { screen = Screen.BUILDER }
        )

        Screen.SETTINGS -> SettingsScreen(
            settings = settings,
            notes = notes,
            onSettings = { persistSettings(it) },
            onNotes = { updated ->
                notes = updated
                store.saveNotes(updated)
            },
            onPickLogo = { logoPicker.launch("image/*") },
            onBack = { screen = Screen.BUILDER }
        )
    }
}

private fun emptyInvoice(settings: Settings): Invoice = Invoice(
    type = DocType.INVOICE,
    number = settings.nextNumbers[DocType.INVOICE] ?: 1,
    money = settings.defaultMoney,
    items = listOf(LineItem())
)

@Composable
private fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = Navy, modifier = Modifier.weight(1f))
        actions()
        if (onBack != null) {
            Spacer(Modifier.width(8.dp))
            Text("رجوع", color = Orange, fontSize = 15.sp, modifier = Modifier.clickable { onBack() }.padding(6.dp))
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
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

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) { content() }
    }
}

// ------------------------------------------------------------------ builder

@Composable
private fun BuilderScreen(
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
    val subtotal = draft.subtotal
    val total = draft.total

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    draft.type.title,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Navy,
                    modifier = Modifier.weight(1f)
                )
                Text("الفواتير", color = Navy, fontSize = 14.sp, modifier = Modifier.clickable { onOpenInvoices() }.padding(6.dp))
                Text("الإعدادات", color = Navy, fontSize = 14.sp, modifier = Modifier.clickable { onOpenSettings() }.padding(6.dp))
            }

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DocType.entries.forEach { type ->
                        Chip(type.title, draft.type == type) {
                            onDraftChange(draft.copy(type = type, number = settings.nextNumbers[type] ?: 1))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Money.entries.forEach { money ->
                        Chip(money.label, draft.money == money) { onDraftChange(draft.copy(money = money)) }
                    }
                }
                Spacer(Modifier.height(12.dp))

                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("رقم ال${draft.type.title}", color = Muted, modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            value = draft.number.toString().padStart(4, '0'),
                            onValueChange = { text ->
                                val digits = text.filter { it.isDigit() }.take(6)
                                onDraftChange(draft.copy(number = digits.toIntOrNull() ?: 1))
                            },
                            singleLine = true,
                            modifier = Modifier.width(120.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(draft.customer.name.ifBlank { "بلا زبون" }, fontSize = 18.sp, color = Navy)
                            if (draft.customer.phone.isNotBlank()) {
                                Text(ltr(draft.customer.phone), color = Muted, fontSize = 14.sp)
                            }
                        }
                        Button(
                            onClick = onPickCustomer,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)
                        ) {
                            Text("اختيار زبون")
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("التاريخ", color = Muted, modifier = Modifier.weight(1f))
                        Text(formatDate(draft.date), color = Navy, fontSize = 18.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))

                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("الملاحظة", color = Muted, modifier = Modifier.weight(1f))
                        Text(
                            if (draft.note.isBlank()) "بلا ملاحظة" else "ملاحظة مختارة",
                            color = Navy,
                            fontSize = 15.sp,
                            modifier = Modifier.clickable { showNotes = true }.padding(6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))

                Text("الأصناف", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Navy)
                Spacer(Modifier.height(8.dp))

                draft.items.forEachIndexed { index, item ->
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = item.name,
                                onValueChange = { name ->
                                    val items = draft.items.toMutableList()
                                    items[index] = item.copy(name = name)
                                    onDraftChange(draft.copy(items = items))
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "حذف",
                                color = Muted,
                                fontSize = 13.sp,
                                modifier = Modifier.clickable {
                                    onDraftChange(draft.copy(items = draft.items.filterIndexed { i, _ -> i != index }))
                                }.padding(6.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                formatMoneyUi(item.total, draft.money),
                                fontSize = 16.sp,
                                color = Navy,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val items = draft.items.toMutableList()
                                    items[index] = item.copy(qty = (item.qty - 1).coerceAtLeast(1))
                                    onDraftChange(draft.copy(items = items))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)
                            ) { Text("-", fontSize = 18.sp) }
                            Text(
                                item.qty.toString(),
                                fontSize = 18.sp,
                                color = Navy,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(44.dp)
                            )
                            Button(
                                onClick = {
                                    val items = draft.items.toMutableList()
                                    items[index] = item.copy(qty = item.qty + 1)
                                    onDraftChange(draft.copy(items = items))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)
                            ) { Text("+", fontSize = 18.sp) }
                            Spacer(Modifier.width(10.dp))
                            OutlinedTextField(
                                value = if (item.unitPrice == 0.0) "" else item.unitPrice.toString(),
                                onValueChange = { text ->
                                    val items = draft.items.toMutableList()
                                    items[index] = item.copy(unitPrice = text.toDoubleOrNull() ?: 0.0)
                                    onDraftChange(draft.copy(items = items))
                                },
                                singleLine = true,
                                modifier = Modifier.width(104.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                Button(
                    onClick = { onDraftChange(draft.copy(items = draft.items + LineItem())) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)
                ) { Text("+ صنف جديد") }
                Spacer(Modifier.height(16.dp))
            }

            Column(modifier = Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("المجموع", color = Muted, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(formatMoneyUi(subtotal, draft.money), color = Navy, fontSize = 16.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("خصم", color = Muted, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = if (draft.discount == 0.0) "" else draft.discount.toString(),
                        onValueChange = { text ->
                            onDraftChange(draft.copy(discount = text.toDoubleOrNull() ?: 0.0))
                        },
                        singleLine = true,
                        placeholder = { Text("0") },
                        modifier = Modifier.width(96.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("الإجمالي", color = Navy, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(formatMoneyUi(total, draft.money), color = Orange, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = onPreview,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Orange)
                ) { Text("معاينة ${draft.type.title}", fontSize = 17.sp) }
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
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}
