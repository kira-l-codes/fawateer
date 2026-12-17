package lb.kiral.fatura.ui

import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import lb.kiral.fatura.data.BackupNotify
import lb.kiral.fatura.data.BackupScheduler
import lb.kiral.fatura.data.DrivePrefs
import lb.kiral.fatura.data.Settings
import lb.kiral.fatura.data.Store
import lb.kiral.fatura.pdf.PdfActions
import lb.kiral.fatura.update.UpdateCheck
import lb.kiral.fatura.update.Updater
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { BUILDER, PREVIEW, CUSTOMERS, INVOICES, SETTINGS, BACKUP, PRODUCTS }

@Composable
fun FaturaApp(store: Store, filesDir: File, openBackupTick: Int = 0) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    // The app opens on the list of what he has written, not on a blank invoice. A new one is the
    // bar's middle button, so starting an invoice costs one tap and reading his own work costs none.
    var screen by remember { mutableStateOf(Screen.INVOICES) }
    // A tap on the backup notice opens the backup section, not the builder. The tick changes on
    // every such tap, so a second one while the app is already open lands there too.
    LaunchedEffect(openBackupTick) {
        if (openBackupTick > 0) screen = Screen.BACKUP
    }
    // The daily copy keeps its own schedule: armed again at every launch in case the phone cleared it.
    LaunchedEffect(Unit) {
        if (DrivePrefs.connected(context)) {
            BackupScheduler.enable(context)
            BackupNotify.ensureChannel(context)
        }
    }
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
    // The unfinished invoices kept on the phone, and which of them the builder is writing into.
    var drafts by remember { mutableStateOf(store.loadDrafts()) }
    var draftId by remember { mutableStateOf("") }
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
    // The same failure said once and then left alone: settings are saved on every typed letter, so
    // a dialog per attempt would be a dialog per letter.
    var storeFailureDismissed by remember { mutableStateOf(false) }
    // The logo image itself did not land, so its path was never written.
    var logoFailed by remember { mutableStateOf(false) }
    // What this launch had to read from a `.bak`, said once, in the app's own words.
    val recovered = remember { store.recoveredFiles() }
    var recoveryAcknowledged by remember { mutableStateOf(false) }
    // Files a newer version of the app wrote: not read, and never written over.
    val newerFiles = remember { store.newerFiles() }
    var newerAcknowledged by remember { mutableStateOf(false) }

    fun noteStoreResult(ok: Boolean) {
        if (ok) {
            storeFailed = false
            storeFailureDismissed = false
        } else {
            storeFailed = true
        }
    }

    // The invoice in progress is written on its own, so a phone call or a closed app cannot lose it.
    // Two seconds after he stops typing, never once per letter: one small write through the same
    // atomic write and `.bak` as every other file. Only an invoice that is not a real one yet is
    // kept this way; editing a saved invoice stays a change he has to save.
    val savingDraft = { candidate: Invoice ->
        worthSavingDraft(candidate) && invoices.none { it.id == candidate.id }
    }
    LaunchedEffect(draft) {
        if (!savingDraft(draft)) return@LaunchedEffect
        delay(2000)
        val saved = withContext(Dispatchers.IO) { store.saveDraft(draft.copy(id = draftId)) }
        if (saved == null) {
            storeFailed = true
        } else {
            draftId = saved.id
            drafts = withContext(Dispatchers.IO) { store.loadDrafts() }
        }
    }

    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var needsInstallPermission by remember { mutableStateOf(false) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    val scope = rememberCoroutineScope()

    // Leaving the app inside those two seconds is the one case the wait cannot cover, so the draft
    // is written once more when the app goes to the background. The write itself goes to the IO
    // threads like the debounced one: stopping is the moment the system is trying to move on, and
    // the disk is not the main thread's to wait for.
    val latestDraft by rememberUpdatedState(draft)
    val latestDraftId by rememberUpdatedState(draftId)
    val latestInvoices by rememberUpdatedState(invoices)
    val lifecycleOwner = LocalContext.current as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                val candidate = latestDraft
                if (worthSavingDraft(candidate) && latestInvoices.none { it.id == candidate.id }) {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) { store.saveDraft(candidate.copy(id = latestDraftId)) }
                        if (saved != null) {
                            draftId = saved.id
                            drafts = withContext(Dispatchers.IO) { store.loadDrafts() }
                        }
                    }
                }
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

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
            val temp = File(filesDir, "logo.tmp")
            // The image goes in whole or not at all: a half copy under the name the settings point
            // at is a broken logo the app has no way to recognise.
            val copied = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                } ?: error("the image could not be read")
                if (!temp.renameTo(target)) error("the image could not be put in place")
            }.isSuccess
            if (copied) {
                settings = settings.copy(logoPath = target.absolutePath)
                noteStoreResult(store.saveSettings(settings))
            } else {
                temp.delete()
                // The path is not written, so the settings keep the logo that is actually on disk.
                logoFailed = true
            }
        }
    }

    fun persistSettings(updated: Settings) {
        settings = updated
        noteStoreResult(store.saveSettings(updated))
    }

    if (storeFailed && !storeFailureDismissed) {
        AlertDialog(
            onDismissRequest = { storeFailureDismissed = true },
            containerColor = Surface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Dimens.cardRadius),
            title = { Text("ما انحفظ", style = FaturaType.headlineMd) },
            text = { Text("ما قدرنا نكتب الملف على الجهاز، فالتغيير مش محفوظ. جرّب مرة تانية، وما تسكّر التطبيق قبل ما ينجح.", style = FaturaType.bodyMd, color = Muted) },
            confirmButton = {
                TextButton(onClick = { storeFailureDismissed = true }) { Text("حسناً", style = FaturaType.labelLg, color = Orange) }
            }
        )
    }

    if (logoFailed) {
        AlertDialog(
            onDismissRequest = { logoFailed = false },
            containerColor = Surface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Dimens.cardRadius),
            title = { Text("ما انحفظ الشعار", style = FaturaType.headlineMd) },
            text = { Text("ما قدرنا ننقل الصورة، فالشعار القديم ضل متل ما هو. جرّب صورة تانية.", style = FaturaType.bodyMd, color = Muted) },
            confirmButton = {
                TextButton(onClick = { logoFailed = false }) { Text("حسناً", style = FaturaType.labelLg, color = Orange) }
            }
        )
    }

    if (recovered.isNotEmpty() && !recoveryAcknowledged) {
        AlertDialog(
            onDismissRequest = { recoveryAcknowledged = true },
            containerColor = Surface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Dimens.cardRadius),
            title = { Text("رجعت البيانات من نسخة محفوظة", style = FaturaType.headlineMd) },
            text = {
                Text(
                    "الملف كان مضروب، فرجّعنا آخر نسخة سليمة منه: ${filesArabic(recovered)}. " +
                        "راجعها، وأول حفظ بيكتب نسخة سليمة مكان الملف المضروب.",
                    style = FaturaType.bodyMd,
                    color = Muted
                )
            },
            confirmButton = {
                TextButton(onClick = { recoveryAcknowledged = true }) { Text("حسناً", style = FaturaType.labelLg, color = Orange) }
            }
        )
    }

    if (newerFiles.isNotEmpty() && !newerAcknowledged) {
        AlertDialog(
            onDismissRequest = { newerAcknowledged = true },
            containerColor = Surface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Dimens.cardRadius),
            title = { Text("الملف من نسخة أحدث", style = FaturaType.headlineMd) },
            text = {
                Text(
                    "${filesArabic(newerFiles)} مكتوبين بنسخة أحدث من التطبيق، فما قريناهم وما رح نكتب فوقهم. " +
                        "حدّث التطبيق وبيضلّوا متل ما هم.",
                    style = FaturaType.bodyMd,
                    color = Muted
                )
            },
            confirmButton = {
                TextButton(onClick = { newerAcknowledged = true }) { Text("حسناً", style = FaturaType.labelLg, color = Orange) }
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

    // The app's first moment: the splash, then straight to the list. Everything the screens need has
    // already been read from the disk above, so the beat hides the read instead of adding to it.
    var showSplash by remember { mutableStateOf(true) }
    // A moment of wall time, on the main looper rather than the composition clock: an instrumented
    // test drives that clock, and a splash that waits on it can hold the app on the splash for a
    // whole run instead of one beat.
    DisposableEffect(Unit) {
        val handler = Handler(Looper.getMainLooper())
        handler.postDelayed({ showSplash = false }, SplashMillis)
        onDispose { handler.removeCallbacksAndMessages(null) }
    }
    if (showSplash) {
        SplashScreen()
        return
    }

    // Back from a root destination returns to the invoices list; only the list lets back leave the app.
    // The backup section is one step inside settings, so back goes there.
    BackHandler(enabled = screen != Screen.INVOICES) {
        screen = if (screen == Screen.BACKUP) Screen.SETTINGS else Screen.INVOICES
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
                // The same rule as the builder's own switch: the new type brings that type's next
                // number with it, so a quote does not print an invoice number. The draft is updated
                // too, because the preview is showing the invoice being written, not a copy of it.
                onTypeChange = { type ->
                    val changed = invoice.copy(type = type, number = settings.nextNumbers[type] ?: 1)
                    previewing = changed
                    draft = changed
                },
                onShare = {
                    val file = PdfActions.write(context, invoice, settings, paper)
                    PdfActions.share(context, file)
                },
                onPrint = {
                    val file = PdfActions.write(context, invoice, settings, paper)
                    PdfActions.print(context, file, invoice.label, paper)
                },
                // The type controls write straight into the settings, so the preview above the sheet
                // redraws on the same tap and nothing has to be applied afterwards.
                onSheetChange = { chosen -> persistSettings(settings.copy(sheet = chosen)) },
                onSavePdf = {
                    // The number is taken here, in the moment the invoice becomes real. A draft only
                    // shows the next number, it never holds it, so two unfinished invoices can both
                    // read 0005 and neither of them can make a saved one repeat it.
                    val alreadySaved = invoice.id.isNotBlank() && invoices.any { it.id == invoice.id }
                    val numbered = if (alreadySaved) invoice else invoice.copy(number = store.nextNumber(invoice.type, settings))
                    val file = PdfActions.write(context, numbered, settings, paper)
                    val uri = PdfActions.saveToDownloads(context, file, PdfActions.downloadName(numbered))
                    if (uri == null) {
                        saveFailed = true
                    } else {
                        // The record is kept in the same tap: a PDF on the phone with nothing in the
                        // list is a document he cannot find again.
                        val wasNew = !alreadySaved
                        Sounds.done()
                        val saved = store.saveInvoice(numbered)
                        if (saved == null) {
                            // The PDF is on the phone; the record is not. Say so instead of
                            // showing a document the list will never have.
                            noteStoreResult(false)
                        } else {
                            noteStoreResult(true)
                            if (wasNew) {
                                val numbers = settings.nextNumbers.toMutableMap()
                                numbers[saved.type] = saved.number + 1
                                persistSettings(settings.copy(nextNumbers = numbers))
                                draft = emptyInvoice(settings.copy(nextNumbers = numbers))
                            }
                            // It is an invoice now, so it leaves the drafts.
                            if (draftId.isNotBlank()) {
                                store.deleteDraft(draftId)
                                draftId = ""
                                drafts = store.loadDrafts()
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
                val written = store.saveCustomer(customer)
                noteStoreResult(written)
                if (written) {
                    customers = store.loadCustomers()
                    draft = draft.copy(customer = customer)
                    screen = Screen.BUILDER
                }
            },
            onDelete = { customer ->
                val written = store.deleteCustomer(customer)
                noteStoreResult(written)
                if (written) customers = store.loadCustomers()
            },
            onBack = {
                customersFromBuilder = false
                screen = Screen.BUILDER
            },
            showBack = customersFromBuilder
        )

        Screen.INVOICES -> InvoicesScreen(
            invoices = invoices,
            drafts = drafts,
            onOpen = { invoice ->
                previewing = invoice
                paper = settings.paper
                savedPdf = null
                screen = Screen.PREVIEW
            },
            onEdit = { invoice ->
                // The same invoice goes into the builder with its id, so saving writes it back
                // instead of making a second copy. It is a real invoice, so it is not kept as a draft.
                draftId = ""
                draft = invoice
                previewing = null
                savedPdf = null
                screen = Screen.BUILDER
            },
            onOpenDraft = { unfinished ->
                // It reopens where he left it. The number on the form is the one it would get if he
                // saved now; the draft itself holds no number.
                draftId = unfinished.id
                draft = unfinished.copy(number = store.nextNumber(unfinished.type, settings))
                previewing = null
                savedPdf = null
                screen = Screen.BUILDER
            },
            onDeleteDraft = { unfinished ->
                val written = store.deleteDraft(unfinished.id)
                noteStoreResult(written)
                if (written) {
                    drafts = store.loadDrafts()
                    if (draftId == unfinished.id) {
                        draftId = ""
                        draft = emptyInvoice(settings)
                    }
                }
            },
            onDelete = { invoice ->
                val written = store.deleteInvoice(invoice.id)
                noteStoreResult(written)
                if (written) {
                    invoices = store.loadInvoices()
                    if (previewing?.id == invoice.id) previewing = null
                }
            },
            onNew = {
                draftId = ""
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
                        // The line carries what the customer needs to read: the product's description
                        // first, then the unit it is sold by. Either one alone is fine, and a product
                        // with neither leaves the line's description empty.
                        desc = listOf(product.desc.trim(), product.unit.trim())
                            .filter { it.isNotEmpty() }
                            .joinToString(" · ")
                    )
                )
                productsFromBuilder = false
                screen = Screen.BUILDER
            },
            onSave = { value, replaced ->
                val catalog = store.saveProduct(value, replaced)
                noteStoreResult(catalog != null)
                if (catalog != null) products = catalog
            },
            onDelete = {
                val catalog = store.deleteProduct(it)
                noteStoreResult(catalog != null)
                if (catalog != null) products = catalog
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
                val written = store.saveNotes(updated)
                noteStoreResult(written)
                if (written) notes = updated
            },
            onPickLogo = { logoPicker.launch("image/*") },
            onOpenBackup = { screen = Screen.BACKUP },
            onBack = { screen = Screen.BUILDER }
        )

        // Its own screen, reached from one row in settings; nothing else in the app knows it exists.
        Screen.BACKUP -> BackupScreen(
            store = store,
            onBack = { screen = Screen.SETTINGS },
            onRestored = {
                // What the copy put back is now what every screen reads.
                settings = store.loadSettings()
                paper = settings.paper
                invoices = store.loadInvoices()
                customers = store.loadCustomers()
                products = store.loadProducts()
                notes = store.loadNotes()
                drafts = store.loadDrafts()
                draftId = ""
                draft = emptyInvoice(settings)
            }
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
                // A new invoice is a new draft: the one already in the list keeps everything he
                // wrote in it, and this one joins it there instead of taking its place.
                draftId = ""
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

/**
 * How long the splash stays. Kira asked for two seconds: long enough to read the name and the credit,
 * short enough that the app does not feel slow. The instrumented tests read this value too, so the
 * capture of the list waits for exactly the time the app holds the splash.
 */
const val SplashMillis = 2000L

private fun emptyInvoice(settings: Settings): Invoice = Invoice(
    type = DocType.INVOICE,
    number = settings.nextNumbers[DocType.INVOICE] ?: 1,
    money = settings.defaultMoney,
    items = listOf(LineItem())
)

/**
 * Whether an invoice in progress says enough to be worth keeping. A builder that was opened and left
 * alone is not: writing it would put an empty draft in the list every time the app starts.
 */
private fun worthSavingDraft(invoice: Invoice): Boolean =
    invoice.id.isNotBlank() ||
        invoice.customer.name.isNotBlank() ||
        invoice.customer.phone.isNotBlank() ||
        invoice.note.isNotBlank() ||
        invoice.discount != 0.0 ||
        invoice.paid != 0.0 ||
        invoice.items.any { it.name.isNotBlank() || it.unitPrice != 0.0 || it.desc.isNotBlank() }

/** The file names a person recognises, for the messages that name which files they are about. */
private fun filesArabic(files: Set<String>): String {
    val names = mapOf(
        "invoices.json" to "الفواتير",
        "drafts.json" to "المسودات",
        "customers.json" to "الزبائن",
        "products.json" to "المنتجات",
        "notes.json" to "الملاحظات",
        "settings.json" to "الإعدادات"
    )
    return files.mapNotNull { names[it] }.sorted().joinToString("، ")
}
