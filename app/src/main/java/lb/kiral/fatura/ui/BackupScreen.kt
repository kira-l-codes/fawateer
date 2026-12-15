package lb.kiral.fatura.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.identity.Identity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lb.kiral.fatura.data.AuthResult
import lb.kiral.fatura.data.BackupApi
import lb.kiral.fatura.data.BackupAuth
import lb.kiral.fatura.data.BackupLogic
import lb.kiral.fatura.data.BackupNotify
import lb.kiral.fatura.data.BackupPreview
import lb.kiral.fatura.data.BackupScheduler
import lb.kiral.fatura.data.BundleRead
import lb.kiral.fatura.data.CopyKind
import lb.kiral.fatura.data.DriveCopy
import lb.kiral.fatura.data.DrivePrefs
import lb.kiral.fatura.data.Store

/** The success green and the warning amber the design uses, kept out of the sheet palette. */
private val Success = Color(0xFF15803D)
private val Warning = Color(0xFFB45309)
private val Danger = Color(0xFFBA1A1A)
private val ErrorTint = Color(0xFF581E00)

/** A copy he picked, with what it holds read out of the copy itself. */
private data class Restoring(val copy: DriveCopy, val read: BundleRead.Ok)

private val stamp = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
private val clock = DateTimeFormatter.ofPattern("HH:mm")
private val shortDate = DateTimeFormatter.ofPattern("dd/MM/yyyy")

private fun stampOf(ms: Long): String = stamp.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
private fun clockOf(ms: Long): String = clock.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

/** «اليوم», «غداً», «أمس», or the date when it is further away. */
private fun dayOf(ms: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (day) {
        today -> "اليوم"
        today.plusDays(1) -> "غداً"
        today.minusDays(1) -> "أمس"
        else -> shortDate.format(day)
    }
}

/**
 * The backup section, drawn from the four approved screens: before linking, after linking with the
 * copies on Drive, and the sheet that shows what a copy holds before anything on the phone changes.
 * It reads and writes only through [Store] and [BackupApi], so no other screen has to know it exists.
 */
@Composable
fun BackupScreen(store: Store, onBack: () -> Unit, onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authClient = remember { Identity.getAuthorizationClient(context) }

    var email by remember { mutableStateOf(DrivePrefs.email(context)) }
    var lastMs by remember { mutableStateOf(DrivePrefs.lastMs(context)) }
    var copies by remember { mutableStateOf<List<DriveCopy>>(emptyList()) }
    var counts by remember { mutableStateOf<Map<String, BackupPreview>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var restoring by remember { mutableStateOf<Restoring?>(null) }
    var askUnlink by remember { mutableStateOf(false) }

    // Android 13 and newer ask before an app may put anything in the shade; it is asked for once,
    // when the link is made, so the first copy can announce itself.
    val notificationPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun askForNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val reconnect = "انتهى الربط مع Google. اضغط «ربط Google Drive» من جديد."

    /** A short-lived token, or null when Google wants him to agree again. */
    suspend fun tokenOrNull(): String? {
        val answer = withContext(Dispatchers.IO) { runCatching { BackupAuth.quiet(context) }.getOrNull() }
        return when (answer) {
            is AuthResult.Token -> answer.token
            is AuthResult.Consent -> {
                DrivePrefs.setReconnect(context, true)
                null
            }
            else -> null
        }
    }

    /** The copies on Drive, newest first, then what each one holds, one at a time as it arrives. */
    suspend fun loadCopies(token: String) {
        val list = runCatching { withContext(Dispatchers.IO) { BackupApi.list(token) } }.getOrNull()
        if (list == null) {
            problem = "تعذّر قراءة النسخ من Drive. تأكد من الإنترنت."
            return
        }
        copies = list
        for (copy in list) {
            if (counts.containsKey(copy.id)) continue
            val text = runCatching { withContext(Dispatchers.IO) { BackupApi.download(token, copy.id) } }
                .getOrNull() ?: continue
            val read = BackupLogic.read(text)
            if (read is BundleRead.Ok) counts = counts + (copy.id to read.preview)
        }
    }

    fun linkWith(token: String) {
        busy = true
        problem = null
        notice = null
        scope.launch {
            val mail = withContext(Dispatchers.IO) { BackupApi.email(token) }
            val now = System.currentTimeMillis()
            val files = withContext(Dispatchers.IO) { store.backupFiles() }
            val first = runCatching {
                withContext(Dispatchers.IO) {
                    BackupApi.uploadAndPrune(token, CopyKind.AUTO, BackupLogic.bundle(files, now), now)
                }
            }
            DrivePrefs.link(context, mail.ifBlank { "حساب Google" })
            email = DrivePrefs.email(context)
            BackupScheduler.enable(context)
            BackupNotify.ensureChannel(context)
            askForNotifications()
            if (first.isFailure) {
                busy = false
                problem = "تم الربط، بس أول نسخة ما نجحت. جرّب «انسخ الآن»."
                return@launch
            }
            DrivePrefs.setLast(context, now)
            lastMs = now
            notice = "تم الربط، وأول نسخة انحفظت"
            loadCopies(token)
            busy = false
        }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val data = result.data
        val token = if (result.resultCode == Activity.RESULT_OK && data != null) {
            runCatching { authClient.getAuthorizationResultFromIntent(data)?.accessToken }.getOrNull()
        } else {
            null
        }
        if (token != null) {
            linkWith(token)
        } else {
            busy = false
            problem = "ما اكتمل الربط. جرّب مرة تانية."
        }
    }

    fun startLink() {
        busy = true
        problem = null
        notice = null
        scope.launch {
            when (val answer = withContext(Dispatchers.IO) { runCatching { BackupAuth.quiet(context) }.getOrNull() }) {
                is AuthResult.Token -> linkWith(answer.token)
                is AuthResult.Consent -> {
                    busy = false
                    consent.launch(IntentSenderRequest.Builder(answer.pending.intentSender).build())
                }
                else -> {
                    busy = false
                    problem = "تعذّر الوصول إلى Google. تأكد من الإنترنت وجرّب."
                }
            }
        }
    }

    fun copyNow() {
        busy = true
        problem = null
        notice = null
        scope.launch {
            val token = tokenOrNull()
            if (token == null) {
                busy = false
                problem = reconnect
                return@launch
            }
            val now = System.currentTimeMillis()
            val files = withContext(Dispatchers.IO) { store.backupFiles() }
            val saved = runCatching {
                withContext(Dispatchers.IO) {
                    BackupApi.uploadAndPrune(token, CopyKind.MANUAL, BackupLogic.bundle(files, now), now)
                }
            }
            busy = false
            if (saved.isFailure) {
                problem = "ما نجح النسخ. تأكد من الإنترنت وجرّب."
                return@launch
            }
            DrivePrefs.setLast(context, now)
            lastMs = now
            notice = "تم أخذ نسخة"
            BackupNotify.done(context, now)
            loadCopies(token)
        }
    }

    fun openRestore(copy: DriveCopy) {
        busy = true
        problem = null
        notice = null
        scope.launch {
            val token = tokenOrNull()
            if (token == null) {
                busy = false
                problem = reconnect
                return@launch
            }
            val text = runCatching { withContext(Dispatchers.IO) { BackupApi.download(token, copy.id) } }.getOrNull()
            busy = false
            if (text == null) {
                problem = "تعذّر تنزيل هذه النسخة."
                return@launch
            }
            when (val read = BackupLogic.read(text)) {
                is BundleRead.Ok -> restoring = Restoring(copy, read)
                is BundleRead.Newer -> problem = "هذه النسخة من إصدار أحدث من التطبيق، وما بتنفتح."
                BundleRead.Broken -> problem = "هذه النسخة تالفة، وما بتنقرأ."
            }
        }
    }

    fun restoreNow(chosen: Restoring) {
        busy = true
        problem = null
        scope.launch {
            val token = tokenOrNull()
            if (token == null) {
                busy = false
                problem = reconnect
                return@launch
            }
            // What is on the phone now is copied first, and the restore does not happen without it:
            // the promise on the sheet is that nothing is replaced before it can be undone.
            val now = System.currentTimeMillis()
            val current = withContext(Dispatchers.IO) { store.backupFiles() }
            val safety = runCatching {
                withContext(Dispatchers.IO) {
                    BackupApi.uploadAndPrune(token, CopyKind.SAFETY, BackupLogic.bundle(current, now), now)
                }
            }
            if (safety.isFailure) {
                busy = false
                problem = "ما قدرنا نحفظ نسخة أمان من وضعك الحالي، فما استرجعنا شي."
                return@launch
            }
            val done = withContext(Dispatchers.IO) { store.restoreFiles(chosen.read.files) }
            busy = false
            if (!done) {
                problem = "تعذّر الاسترجاع، وبياناتك كما هي."
                return@launch
            }
            restoring = null
            notice = "تم الاسترجاع من نسخة " + BackupLogic.previewTitle(chosen.read.preview)
            onRestored()
            loadCopies(token)
        }
    }

    fun unlink() {
        DrivePrefs.unlink(context)
        BackupScheduler.disable(context)
        email = ""
        lastMs = 0L
        copies = emptyList()
        counts = emptyMap()
        notice = "انفصل الربط. النسخ اللي عالـDrive ما انحذفت."
    }

    LaunchedEffect(Unit) {
        if (email.isNotBlank()) {
            BackupScheduler.enable(context)
            val token = tokenOrNull()
            if (token != null) loadCopies(token)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            FaturaTopBar(title = "النسخ الاحتياطي", onBack = onBack)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.gutter)
            ) {
                Spacer(Modifier.height(Dimens.gutter))
                if (email.isBlank()) {
                    BeforeLink(busy = busy, onLink = { startLink() })
                } else {
                    LinkedCard(
                        email = email,
                        lastMs = lastMs,
                        busy = busy,
                        canRestore = copies.isNotEmpty(),
                        onCopyNow = { copyNow() },
                        onRestore = { copies.firstOrNull()?.let { openRestore(it) } }
                    )
                    Spacer(Modifier.height(Dimens.cardGap))
                    Text(
                        "النسخ المحفوظة",
                        style = FaturaType.labelLg,
                        color = Muted,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                        textAlign = TextAlign.Right
                    )
                    FaturaCard(padding = PaddingValues(0.dp)) {
                        if (copies.isEmpty()) {
                            Text(
                                "لا توجد نسخ بعد. «انسخ الآن» بتعمل أول واحدة.",
                                style = FaturaType.bodyMd,
                                color = Muted,
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                textAlign = TextAlign.Right
                            )
                        }
                        copies.forEachIndexed { index, copy ->
                            if (index > 0) Hairline()
                            CopyRow(
                                copy = copy,
                                preview = counts[copy.id],
                                newest = index == 0,
                                onClick = { openRestore(copy) }
                            )
                        }
                    }
                }

                problem?.let {
                    Spacer(Modifier.height(Dimens.cardGap))
                    Text(
                        it,
                        style = FaturaType.bodyMd,
                        color = Danger,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        textAlign = TextAlign.Right
                    )
                }
                notice?.let {
                    Spacer(Modifier.height(Dimens.cardGap))
                    Text(
                        it,
                        style = FaturaType.bodyMd,
                        color = Success,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        textAlign = TextAlign.Right
                    )
                }

                if (email.isNotBlank()) {
                    Spacer(Modifier.height(Dimens.gutter))
                    Box(
                        modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.rowHeight).clickable { askUnlink = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("فصل الربط", style = FaturaType.labelLg, color = Danger)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        restoring?.let { chosen ->
            RestoreSheet(
                chosen = chosen,
                busy = busy,
                onConfirm = { restoreNow(chosen) },
                onCancel = { if (!busy) restoring = null }
            )
        }
    }

    if (askUnlink) {
        AlertDialog(
            onDismissRequest = { askUnlink = false },
            title = { Text("فصل الربط؟", style = FaturaType.titleMd) },
            text = {
                Text(
                    "النسخ اللي عالـDrive ما بتنحذف، بس التطبيق بيبطّل يعمل نسخ تلقائية لحدا ما تربط من جديد.",
                    style = FaturaType.bodyMd,
                    color = Muted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askUnlink = false
                    unlink()
                }) { Text("فصل", style = FaturaType.labelLg, color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { askUnlink = false }) { Text("إلغاء", style = FaturaType.labelLg, color = Muted) }
            }
        )
    }
}

@Composable
private fun BeforeLink(busy: Boolean, onLink: () -> Unit) {
    FaturaCard(padding = PaddingValues(24.dp)) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(Subtle, RoundedCornerShape(12.dp))
                .border(1.dp, Line, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.CloudUpload, contentDescription = null, tint = Navy, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "كل يوم تُحفظ نسخة من فواتيرك وزبائنك على Google Drive الخاص بك",
            style = FaturaType.bodyMd.copy(fontSize = 16.sp, lineHeight = 24.sp),
            color = Navy,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Right
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "النسخة في مجلد خاص بهذا التطبيق، لا يراها أحد غيرك",
            style = FaturaType.bodyMd,
            color = Muted,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Right
        )
        Spacer(Modifier.height(8.dp))
        Text(
            buildAnnotatedString {
                append("نحتفظ بآخر ")
                withStyle(SpanStyle(fontFamily = FaturaType.monoMd.fontFamily, fontWeight = FaturaType.monoMd.fontWeight)) {
                    append("7")
                }
                append(" نسخ، والأقدم تُحذف")
            },
            style = FaturaType.bodyMd,
            color = Muted,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Right
        )
    }
    Spacer(Modifier.height(Dimens.cardGap))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.rowHeight)
            .background(if (busy) Orange.copy(alpha = 0.5f) else Orange, RoundedCornerShape(Dimens.fieldRadius))
            .clickable(enabled = !busy) { onLink() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Outlined.CloudUpload, contentDescription = null, tint = Surface, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("ربط Google Drive", style = FaturaType.labelLg, color = Surface)
    }
    Spacer(Modifier.height(8.dp))
    Text(
        "لا يمكن الاسترجاع قبل الربط",
        style = FaturaType.bodyMd,
        color = Muted,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center
    )
}

@Composable
private fun LinkedCard(
    email: String,
    lastMs: Long,
    busy: Boolean,
    canRestore: Boolean,
    onCopyNow: () -> Unit,
    onRestore: () -> Unit
) {
    FaturaCard(padding = PaddingValues(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(8.dp).background(Success, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text("مرتبط", style = FaturaType.titleMd)
            Spacer(Modifier.weight(1f))
            Text(email, style = FaturaType.monoSm, maxLines = 1)
        }
        Spacer(Modifier.height(12.dp))
        Hairline()
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("آخر نسخة: " + if (lastMs > 0) dayOf(lastMs) else "—", style = FaturaType.bodyMd, color = Muted)
            Spacer(Modifier.weight(1f))
            if (lastMs > 0) Text(clockOf(lastMs), style = FaturaType.monoMd)
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "النسخة القادمة تلقائياً: " + if (lastMs > 0) dayOf(lastMs + 24L * 60 * 60 * 1000) else "—",
                style = FaturaType.bodyMd,
                color = Muted
            )
            Spacer(Modifier.weight(1f))
            if (lastMs > 0) Text(clockOf(lastMs), style = FaturaType.monoMd)
        }
    }
    Spacer(Modifier.height(Dimens.cardGap))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(Dimens.rowHeight)
                .background(if (busy) Orange.copy(alpha = 0.5f) else Orange, RoundedCornerShape(Dimens.fieldRadius))
                .clickable(enabled = !busy) { onCopyNow() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text("انسخ الآن", style = FaturaType.labelLg, color = Surface)
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .height(Dimens.rowHeight)
                .background(Surface, RoundedCornerShape(Dimens.fieldRadius))
                .border(1.dp, Line, RoundedCornerShape(Dimens.fieldRadius))
                .clickable(enabled = !busy && canRestore) { onRestore() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                "استرجاع",
                style = FaturaType.labelLg,
                color = if (canRestore) Navy else Muted.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
private fun CopyRow(copy: DriveCopy, preview: BackupPreview?, newest: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stampOf(copy.atMs), style = FaturaType.monoMd)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (newest) Badge(text = "الأحدث", color = ErrorTint, fill = Tint, border = null)
                Badge(text = copy.kind.label, color = Muted, fill = Subtle, border = Line)
            }
        }
        Spacer(Modifier.height(4.dp))
        // One AnnotatedString either way: a when that mixes String and AnnotatedString branches
        // gives an Any, and Text has no overload for that.
        val counts: AnnotatedString = when {
            preview == null -> AnnotatedString("…")
            preview.empty -> AnnotatedString("فارغة")
            else -> buildAnnotatedString {
                withStyle(SpanStyle(fontFamily = FaturaType.monoSm.fontFamily, fontWeight = FaturaType.monoSm.fontWeight)) {
                    append(preview.invoices.toString())
                }
                append(" فاتورة · ")
                withStyle(SpanStyle(fontFamily = FaturaType.monoSm.fontFamily, fontWeight = FaturaType.monoSm.fontWeight)) {
                    append(preview.quotes.toString())
                }
                append(" عرض سعر")
            }
        }
        Text(
            counts,
            style = FaturaType.bodyMd,
            color = Muted,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Right
        )
    }
}

@Composable
private fun Badge(text: String, color: Color, fill: Color, border: Color?) {
    Box(
        modifier = Modifier
            .background(fill, RoundedCornerShape(Dimens.chipRadius))
            .then(if (border != null) Modifier.border(1.dp, border, RoundedCornerShape(Dimens.chipRadius)) else Modifier)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text, style = FaturaType.small, color = color)
    }
}

/** The sheet that shows a copy's contents, then takes the yes or the no. */
@Composable
private fun RestoreSheet(chosen: Restoring, busy: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val preview = chosen.read.preview
    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().background(Navy.copy(alpha = 0.4f)).clickable { onCancel() })
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Surface, RoundedCornerShape(topStart = Dimens.cardRadius, topEnd = Dimens.cardRadius))
                .border(1.dp, Line, RoundedCornerShape(topStart = Dimens.cardRadius, topEnd = Dimens.cardRadius))
                .padding(24.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.size(width = 40.dp, height = 4.dp).background(Line, CircleShape))
            }
            Spacer(Modifier.height(16.dp))
            Text(
                buildAnnotatedString {
                    append("استرجاع نسخة ")
                    withStyle(SpanStyle(fontFamily = FaturaType.monoMd.fontFamily, fontWeight = FaturaType.monoMd.fontWeight)) {
                        append(BackupLogic.previewTitle(preview))
                    }
                },
                style = FaturaType.titleLg,
                color = Navy,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Right
            )
            Spacer(Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Line, RoundedCornerShape(Dimens.fieldRadius))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Subtle, RoundedCornerShape(topStart = Dimens.fieldRadius, topEnd = Dimens.fieldRadius))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("محتوى النسخة", style = FaturaType.labelLg, color = Navy)
                }
                Hairline()
                CountRow("فواتير", preview.invoices)
                Hairline()
                CountRow("عروض سعر", preview.quotes)
                Hairline()
                CountRow("إيصالات", preview.receipts)
                Hairline()
                CountRow("زبائن", preview.customers)
            }
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = Warning, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "سنحفظ نسخة أمان من بياناتك الحالية قبل الاسترجاع، وما يُستبدل شيء قبل أن تراه",
                    style = FaturaType.bodyMd,
                    color = Muted,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Right
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimens.rowHeight)
                    .background(if (busy) Orange.copy(alpha = 0.5f) else Orange, RoundedCornerShape(Dimens.fieldRadius))
                    .clickable(enabled = !busy) { onConfirm() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text("استرجاع هذه النسخة", style = FaturaType.labelLg, color = Surface)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimens.rowHeight)
                    .background(Surface, RoundedCornerShape(Dimens.fieldRadius))
                    .border(1.dp, Line, RoundedCornerShape(Dimens.fieldRadius))
                    .clickable(enabled = !busy) { onCancel() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text("إلغاء", style = FaturaType.labelLg, color = Navy)
            }
        }
    }
}

@Composable
private fun CountRow(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = FaturaType.bodyMd, color = Muted)
        Spacer(Modifier.weight(1f))
        Text(count.toString(), style = FaturaType.monoMd)
    }
}
