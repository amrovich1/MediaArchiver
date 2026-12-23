package com.mediaarchiver.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.security.VaultPinUnlockOutcome
import com.mediaarchiver.security.VaultStore
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.viewmodel.LibraryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom

internal enum class VaultDialog { CHANGE_PIN, DECOY, RECOVER, SHOW_CODE }

private val IMAGES = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")
private val TEXTS = setOf("txt", "srt", "vtt", "ass", "json", "csv", "md", "log")

private fun extOf(t: DownloadTaskEntity) =
    t.displayPath.substringAfterLast('.', t.targetFormat).lowercase()

internal fun isViewableInVault(t: DownloadTaskEntity) =
    VaultStore.isEncrypted(t) && extOf(t).let { it in IMAGES || it in TEXTS || it == "pdf" }

/** App-wide: auto-lock on background, progress, and the system delete prompt. */
@Composable
fun VaultHost(viewModel: LibraryViewModel, onStopVaultMedia: () -> Unit = {}) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            val rotating = (context as? Activity)?.isChangingConfigurations == true
            if (event == Lifecycle.Event.ON_STOP && !rotating) {
                viewModel.setPrivateVaultUnlocked(false)
                onStopVaultMedia()
                VaultStore.wipePlayCache(context)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val request by VaultStore.consent.collectAsState()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        VaultStore.consent.value?.second?.complete(it.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(request) {
        request?.let { launcher.launch(IntentSenderRequest.Builder(it.first).build()) }
    }

    val progress by VaultStore.progress.collectAsState()
    progress?.let { p ->
        if (request == null) Dialog(onDismissRequest = {}) {
            Column(
                Modifier.background(VeloDS.colors.surface).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val ar = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
                Text(
                    (if (ar) "جارٍ معالجة الملف… " else "Processing file… ") + "${(p * 100).toInt()}%",
                    color = VeloDS.colors.textPrimary,
                    style = VeloDS.type.body
                )
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private fun newRecoveryCode(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    val random = SecureRandom()
    return String(CharArray(12) { chars[random.nextInt(chars.length)] })
}

@Composable
internal fun VaultPinDialog(
    mode: VaultDialog,
    ar: Boolean,
    onMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var proof by remember(mode) { mutableStateOf("") }
    var pin by remember(mode) { mutableStateOf("") }
    var again by remember(mode) { mutableStateOf("") }
    val code = remember(mode) { newRecoveryCode() }

    fun digits(v: String) = v.filter(Char::isDigit).take(6)

    fun submit() {
        if (mode == VaultDialog.SHOW_CODE) {
            VeloSecurePrefs.saveVaultRecovery(context, code)
            onClose()
            return
        }
        val waitMs = VeloSecurePrefs.vaultLockRemainingMs(context)
        if (waitMs > 0L) {
            val secs = (waitMs + 999L) / 1000L
            onMessage(if (ar) "محاولات خاطئة كثيرة. انتظر $secs ثانية" else "Too many wrong tries. Wait ${secs}s")
            return
        }
        val proven = if (mode == VaultDialog.RECOVER) {
            VeloSecurePrefs.checkVaultRecovery(context, proof)
        } else {
            VeloSecurePrefs.verifyVaultPin(context, proof) == VaultPinUnlockOutcome.REAL_VAULT
        }
        if (!proven) {
            VeloSecurePrefs.noteVaultFail(context)
            val newWaitMs = VeloSecurePrefs.vaultLockRemainingMs(context)
            if (newWaitMs > 0L) {
                val secs = (newWaitMs + 999L) / 1000L
                onMessage(if (ar) "محاولات خاطئة كثيرة. انتظر $secs ثانية" else "Too many wrong tries. Wait ${secs}s")
            } else {
                val left = VeloSecurePrefs.vaultAttemptsLeftBeforeLock(context)
                onMessage(
                    if (ar) "الرمز الحالي غير صحيح • متبقي $left محاولات"
                    else "Current code is incorrect • $left tries left"
                )
            }
            return
        }
        VeloSecurePrefs.clearVaultFails(context)
        val removingDecoy = mode == VaultDialog.DECOY && pin.isEmpty() && again.isEmpty()
        val error = when {
            !removingDecoy && (pin.length < 4 || pin != again) ->
                if (ar) "أدخل رمزين متطابقين من 4 إلى 6 أرقام" else "Enter two matching 4–6 digit PINs"
            mode == VaultDialog.DECOY && !VeloSecurePrefs.setVaultDecoyPin(context, pin) ->
                if (ar) "اختر رمزاً مختلفاً بنفس عدد أرقام رمزك" else "Use a different PIN with the same length as yours"
            mode != VaultDialog.DECOY && !VeloSecurePrefs.setVaultRealPin(context, pin) ->
                if (ar) "اختر رمزاً مختلفاً" else "Choose a different PIN"
            else -> null
        }
        if (error != null) {
            onMessage(error)
            return
        }
        // A used recovery code is replaced at the next unlock.
        if (mode == VaultDialog.RECOVER) VeloSecurePrefs.clearVaultRecovery(context)
        onMessage(if (ar) "تم الحفظ" else "Saved")
        onClose()
    }

    VeloDialog(
        visible = true,
        onDismiss = onClose,
        title = when (mode) {
            VaultDialog.CHANGE_PIN -> if (ar) "تغيير الرمز" else "Change PIN"
            VaultDialog.DECOY -> if (ar) "الرمز المموّه" else "Decoy PIN"
            VaultDialog.RECOVER -> if (ar) "استعادة الدخول" else "Recover access"
            VaultDialog.SHOW_CODE -> if (ar) "رمز الاستعادة" else "Recovery code"
        },
        confirmLabel = if (mode == VaultDialog.SHOW_CODE) {
            if (ar) "كتبته واحتفظت به" else "I wrote it down"
        } else {
            if (ar) "حفظ" else "Save"
        },
        dismissLabel = if (ar) "إلغاء" else "Cancel",
        onConfirm = ::submit
    ) {
        if (mode == VaultDialog.SHOW_CODE) {
            Text(code.chunked(4).joinToString("-"), style = VeloDS.type.title, color = VeloDS.colors.textPrimary)
            Text(
                if (ar) "يظهر مرة واحدة. تحتاجه إذا نسيت الرمز." else "Shown once. You need it if you forget your PIN.",
                style = VeloDS.type.caption,
                color = VeloDS.colors.textSecondary
            )
        } else {
            if (mode == VaultDialog.DECOY) {
                Text(
                    if (ar) "تفعيل الرمز المموّه يعطّل البصمة تلقائياً لمنع تجاوز الخزنة المموّهة."
                    else "Enabling a Decoy PIN automatically disables biometrics so biometrics cannot bypass it.",
                    style = VeloDS.type.caption,
                    color = VeloDS.colors.textSecondary
                )
            }
            VeloTextField(
                value = proof,
                onValueChange = { proof = if (mode == VaultDialog.RECOVER) it.take(20) else digits(it) },
                placeholder = if (mode == VaultDialog.RECOVER) {
                    if (ar) "رمز الاستعادة" else "Recovery code"
                } else {
                    if (ar) "الرمز الحالي" else "Current PIN"
                }
            )
            VeloTextField(
                value = pin,
                onValueChange = { pin = digits(it) },
                placeholder = if (mode == VaultDialog.DECOY) {
                    if (ar) "الرمز المموّه (فارغ للإزالة)" else "Decoy PIN (blank removes)"
                } else {
                    if (ar) "الرمز الجديد" else "New PIN"
                },
                numeric = true,
                visualTransformation = PasswordVisualTransformation()
            )
            VeloTextField(
                value = again,
                onValueChange = { again = digits(it) },
                placeholder = if (ar) "أعد كتابته" else "Repeat it",
                numeric = true,
                visualTransformation = PasswordVisualTransformation()
            )
        }
    }
}

@Composable
internal fun VaultViewer(task: DownloadTaskEntity, ar: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    var file by remember(task.id) { mutableStateOf<Uri?>(null) }
    var page by remember(task.id) { mutableStateOf(0) }
    var pages by remember(task.id) { mutableStateOf(1) }
    var bitmap by remember(task.id) { mutableStateOf<Bitmap?>(null) }
    var text by remember(task.id) { mutableStateOf("") }
    val ext = extOf(task)

    DisposableEffect(task.id) {
        onDispose {
            bitmap?.recycle()
            bitmap = null
            VaultStore.wipePlayCache(context)
        }
    }
    LaunchedEffect(task.id) { file = VaultStore.openForPlayback(context, task) }
    LaunchedEffect(file, page) {
        val path = file?.path ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching {
                if (ext == "pdf") {
                    PdfRenderer(ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
                        pages = pdf.pageCount
                        pdf.openPage(page).use { p ->
                            val b = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888)
                            b.eraseColor(android.graphics.Color.WHITE)
                            p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmap = b
                        }
                    }
                } else if (ext in TEXTS) {
                    text = File(path).bufferedReader().use { r ->
                        val buf = CharArray(100_000)
                        String(buf, 0, r.read(buf).coerceAtLeast(0))
                    }
                }
            }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(VeloDS.colors.background).padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VeloButton(text = if (ar) "إغلاق" else "Close", variant = VeloButtonVariant.Secondary, onClick = onClose)
                if (pages > 1) {
                    VeloButton(
                        text = if (ar) "السابق" else "Previous",
                        variant = VeloButtonVariant.Ghost,
                        onClick = { if (page > 0) page-- }
                    )
                    VeloButton(
                        text = (if (ar) "التالي " else "Next ") + "${page + 1}/$pages",
                        variant = VeloButtonVariant.Ghost,
                        onClick = { if (page < pages - 1) page++ }
                    )
                }
            }
            val shown = bitmap
            when {
                ext in IMAGES -> AsyncImage(
                    model = file,
                    contentDescription = task.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
                shown != null -> Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = task.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
                else -> Text(
                    text,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    color = VeloDS.colors.textPrimary,
                    style = VeloDS.type.body
                )
            }
        }
    }
}
