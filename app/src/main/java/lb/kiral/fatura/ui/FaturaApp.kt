package lb.kiral.fatura.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import lb.kiral.fatura.BuildConfig
import lb.kiral.fatura.Customer
import lb.kiral.fatura.DocType
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.LineItem
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.data.Store
import lb.kiral.fatura.pdf.PdfActions
import lb.kiral.fatura.update.UpdateCheck
import lb.kiral.fatura.update.Updater
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { BUILDER, PREVIEW, CUSTOMERS, INVOICES, SETTINGS, PRODUCTS }

@Composable
fun FaturaApp(store: Store, filesDir: File) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    var screen by remember { mutableStateOf(Screen.BUILDER) }
    // The clips are loaded once, off the tap path, and the switch follows the settings.
    LaunchedEffect(Unit) { Sounds.load(context) }
    var settings by remember { mutableStateOf(store.loadSettings()) }
    LaunchedEffect(settings.soundOn) { Sounds.setEnabled(settings.soundOn) }
    var invoices by remember { mutableStateOf(store.loadInvoices()) }
    var customers by remember { mutableStateOf(store.loadCustomers()) }
    var products by remember { mutableStateOf(store.loadProducts()) }
    var notes by remember { mutableStateOf(store.loadNotes()) }
    var paper by remember { mutableStateOf(settings.paper) }
    var previewing by remember { mutableStateOf<Invoice?>(null) }
    var draft by remember { mutableStateOf(emptyInvoice(settings)) }
    var update by remember { mutableStateOf<UpdateCheck.Release?>(null) }
    // True when the customer list was opened from the builder, so it can offer the way back to the draft.
    var customersFromBuilder by remember { mutableStateOf(false) }
    // True when the catalog was opened from the builder, so a tap fills a line instead of editing.
    var productsFromBuilder by remember { mutableStateOf(false) }
    // Where the last save put the PDF on the phone, so the sheet can offer to open it.
    var savedPdf by remember { mutableStateOf<Uri?>(null) }
    var saveFailed by remember { mutableStateOf(false) }
    // True when the store could not write a file: the change on screen is not on the disk.
    var storeFailed by remember { mutableStateOf(false) }

    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var needsInstallPermission by remember { mutableStateOf(false) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val release = withContext(Dispatchers.IO) { UpdateCheck.latest() }
        if (release != null &&
            UpdateCheck.isNewer(release.tag, UpdateCheck.localVersionOverride ?: BuildConfig.VERSION_NAME) &&
            release.tag != settings.skippedVersion
        ) {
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
            if (!store.saveSettings(settings)) storeFailed = true
        }
    }

    fun persistSettings(updated: Settings) {
        settings = updated
        if (!store.saveSettings(updated)) storeFailed = true
    }

    if (storeFailed) {
        AlertDialog(
            onDismissRequest = { storeFailed = false },
            containerColor = Surface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Dimens.cardRadius),
            title = { Text("ما انحفظ", style = FaturaType.headlineMd) },
            text = { Text("ما قدرنا نكتب الملف على الجهاز، فالتغيير مش محفوظ. جرّب مرة تانية، وما تسكّر التطبيق قبل ما ينجح.", style = FaturaType.bodyMd, color = Muted) },
            confirmButton = {
                TextButton(onClick = { storeFailed = false }) { Text("حسناً", style = FaturaType.labelLg, color = Orange) }
            }
        )
    }

    if (saveFailed) {
        AlertDialog(
            onDismissRequest = { saveFailed = false },
            containerColor = Surface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Dimens.cardRadius),
            title = { Text("ما نزل الملف", style = FaturaType.headlineMd) },
            text = { Text("ما قدرنا نحفظ الـ PDF بالتنزيلات. جرّب مرة تانية.", style = FaturaType.bodyMd, color = Muted) },
            confirmButton = {
                TextButton(onClick = { saveFailed = false }) { Text("حسناً", style = FaturaType.labelLg, color = Orange) }
            }
        )
    }

    update?.let { release ->
        AlertDialog(
            onDismissRequest = { if (!downloading) update = null },
            containerColor = Surface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Dimens.cardRadius),
            title = { Text("في نسخة جديدة ${release.tag}", style = FaturaType.headlineMd) },
            text = {
                Text(
                    when {
                        downloading -> "بنزّل التحديث… ${(progress * 100).toInt()}%"
                        needsInstallPermission ->
                            "نزّل التحديث، بس النظام ما بيعطي هالتطبيق إذن التثبيت. افتح الإعدادات وفعّل «تثبيت التطبيقات من هذا المصدر» وبعدها رجاع واضغط تثبيت."
                        updateError != null -> updateError!!
                        else -> "التحديث بينزّل هون وبيفتح شاشة التثبيت تبع النظام. بياناتك وفواتيرك ما بتنمسح."
                    },
                    style = FaturaType.bodyMd,
                    color = Muted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val apk = downloadedApk
                        when {
                            needsInstallPermission && apk != null -> {
                                if (Updater.canInstall(context)) {
                                    runCatching { Updater.install(context, apk) }
                                        .onFailure { updateError = "ما قدرنا نفتح شاشة التثبيت." }
                                } else {
                                    Updater.openInstallPermission(context)
                                }
                            }
                            downloading -> Unit
                            else -> {
                                downloading = true
                                updateError = null
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching { Updater.download(context, release.apkUrl) { value -> progress = value } }
                                    }
                                    downloading = false
                                    result.onSuccess { file ->
                                        downloadedApk = file
                                        if (Updater.canInstall(context)) {
                                            runCatching { Updater.install(context, file) }
                                                .onFailure { updateError = "ما قدرنا نفتح شاشة التثبيت." }
                                        } else {
                                            needsInstallPermission = true
                                        }
                                    }.onFailure { error ->
                                        updateError = "التحديث ما نزل: ${error.message ?: "خطأ غير معروف"}"
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Text(
                        when {
                            downloading -> "عم ينزل…"
                            needsInstallPermission -> "تثبيت"
                            else -> "تحديث"
                        },
                        style = FaturaType.labelLg,
                        color = Orange
                    )
                }
            },
            dismissButton = {
                if (!downloading) {
                    TextButton(onClick = {
                        persistSettings(settings.copy(skippedVersion = release.tag))
                        update = null
                    }) { Text("تخطي هذه النسخة", style = FaturaType.labelLg, color = Muted) }
                }
            }
        )
    }

    // Back from a root destination returns to the invoices list; only the list lets back leave the app.
    BackHandler(enabled = screen != Screen.INVOICES) {
        screen = Screen.INVOICES
    }

    Column(modifier = Modifier.fillMaxSize()) {
    Box(modifier = Modifier.weight(1f)) {
    when (screen) {
        Screen.BUILDER -> BuilderScreen(
            draft = draft,
            settings = settings,
            notes = notes,
            onDraftChange = { draft = it },
            onPickCustomer = {
                customersFromBuilder = true
                screen = Screen.CUSTOMERS
            },
            onOpenInvoices = { screen = Screen.INVOICES },
            onOpenProducts = {
                productsFromBuilder = true
                screen = Screen.PRODUCTS
            },
            onOpenSettings = { screen = Screen.SETTINGS },
            onPreview = {
                previewing = draft
                savedPdf = null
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
                    val file = PdfActions.write(context, invoice, settings, paper)
                    PdfActions.share(context, file)
                },
                onPrint = {
                    val file = PdfActions.write(context, invoice, settings, paper)
                    PdfActions.print(context, file, invoice.label, paper)
                },
                onSavePdf = {
                    val file = PdfActions.write(context, invoice, settings, paper)
                    val uri = PdfActions.saveToDownloads(context, file, PdfActions.downloadName(invoice))
                    if (uri == null) {
                        saveFailed = true
                    } else {
                        // The record is kept in the same tap: a PDF on the phone with nothing in the
                        // list is a document he cannot find again.
                        val wasNew = invoice.id.isBlank()
                        Sounds.done()
                        val saved = store.saveInvoice(invoice)
                        if (saved == null) {
                            // The PDF is on the phone; the record is not. Say so instead of
                            // showing a document the list will never have.
                            storeFailed = true
                        } else {
                            if (wasNew) {
                                val numbers = settings.nextNumbers.toMutableMap()
                                numbers[saved.type] = saved.number + 1
                                persistSettings(settings.copy(nextNumbers = numbers))
                                draft = emptyInvoice(settings.copy(nextNumbers = numbers))
                            }
                            invoices = store.loadInvoices()
                            previewing = saved
                            savedPdf = uri
                        }
                    }
                },
                savedPdf = savedPdf,
                onOpenSavedPdf = { savedPdf?.let { PdfActions.open(context, it) } },
                onBack = {
                    // Back from a saved document goes to the list it now belongs to.
                    screen = if ((previewing ?: draft).id.isNotBlank()) Screen.INVOICES else Screen.BUILDER
                }
            )
        }

        Screen.CUSTOMERS -> CustomersScreen(
            customers = customers,
            invoices = invoices,
            onPick = { customer ->
                draft = draft.copy(customer = customer)
                screen = Screen.BUILDER
            },
            onAdd = { customer ->
                if (store.saveCustomer(customer)) {
                    customers = store.loadCustomers()
                    draft = draft.copy(customer = customer)
                    screen = Screen.BUILDER
                } else {
                    storeFailed = true
                }
            },
            onDelete = { customer ->
                if (store.deleteCustomer(customer)) {
                    customers = store.loadCustomers()
                } else {
                    storeFailed = true
                }
            },
            onBack = {
                customersFromBuilder = false
                screen = Screen.BUILDER
            },
            showBack = customersFromBuilder
        )

        Screen.INVOICES -> InvoicesScreen(
            invoices = invoices,
            onOpen = { invoice ->
                previewing = invoice
                paper = settings.paper
                savedPdf = null
                screen = Screen.PREVIEW
            },
            onEdit = { invoice ->
                // The same invoice goes into the builder with its id, so saving writes it back
                // instead of making a second copy.
                draft = invoice
                previewing = null
                savedPdf = null
                screen = Screen.BUILDER
            },
            onDelete = { invoice ->
                if (store.deleteInvoice(invoice.id)) {
                    invoices = store.loadInvoices()
                    if (previewing?.id == invoice.id) previewing = null
                } else {
                    storeFailed = true
                }
            },
            onNew = {
                draft = emptyInvoice(settings)
                screen = Screen.BUILDER
            },
            onBack = { screen = Screen.BUILDER },
            onSettings = { screen = Screen.SETTINGS }
        )

        Screen.PRODUCTS -> ProductsScreen(
            products = products,
            picking = productsFromBuilder,
            draftMoney = draft.money,
            onPick = { product ->
                // The picked product becomes a line of its own, and an untouched empty line left
                // over from the start of the draft is dropped rather than billed as a blank row.
                val kept = draft.items.filterNot { it.name.isBlank() && it.unitPrice == 0.0 && it.desc.isBlank() }
                draft = draft.copy(
                    items = kept + LineItem(
                        name = product.name,
                        qty = 1,
                        unitPrice = product.price,
                        desc = product.unit
                    )
                )
                productsFromBuilder = false
                screen = Screen.BUILDER
            },
            onSave = { value, replaced ->
                val catalog = store.saveProduct(value, replaced)
                if (catalog != null) products = catalog else storeFailed = true
            },
            onDelete = {
                val catalog = store.deleteProduct(it)
                if (catalog != null) products = catalog else storeFailed = true
            },
            onBack = {
                productsFromBuilder = false
                screen = Screen.BUILDER
            }
        )

        Screen.SETTINGS -> SettingsScreen(
            settings = settings,
            notes = notes,
            onSettings = { persistSettings(it) },
            onNotes = { updated ->
                if (store.saveNotes(updated)) {
                    notes = updated
                } else {
                    storeFailed = true
                }
            },
            onPickLogo = { logoPicker.launch("image/*") },
            onBack = { screen = Screen.BUILDER }
        )
    }
    }
    if (screen == Screen.INVOICES || screen == Screen.CUSTOMERS || screen == Screen.SETTINGS || screen == Screen.PRODUCTS) {
        FaturaBottomBar(
            onInvoices = { screen = Screen.INVOICES },
            onCustomers = {
                customersFromBuilder = false
                screen = Screen.CUSTOMERS
            },
            onSettings = { screen = Screen.SETTINGS },
            onProducts = {
                productsFromBuilder = false
                screen = Screen.PRODUCTS
            },
            onNew = {
                draft = emptyInvoice(settings)
                screen = Screen.BUILDER
            },
            invoicesSelected = screen == Screen.INVOICES,
            customersSelected = screen == Screen.CUSTOMERS,
            settingsSelected = screen == Screen.SETTINGS,
            productsSelected = screen == Screen.PRODUCTS
        )
    }
    }
}

private fun emptyInvoice(settings: Settings): Invoice = Invoice(
    type = DocType.INVOICE,
    number = settings.nextNumbers[DocType.INVOICE] ?: 1,
    money = settings.defaultMoney,
    items = listOf(LineItem())
)
