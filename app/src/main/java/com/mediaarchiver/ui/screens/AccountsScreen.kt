package com.mediaarchiver.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.fragment.app.FragmentActivity
import com.mediaarchiver.R
import com.mediaarchiver.security.AccountStatus
import com.mediaarchiver.security.BiometricAuthHelper
import com.mediaarchiver.security.PlatformAccountItem
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AccountsSettingsSubPage(
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = VeloDS.colors
    val scope = rememberCoroutineScope()

    var refreshTick by remember { mutableIntStateOf(0) }
    val accounts = remember(refreshTick) { VeloSecurePrefs.listPlatformAccounts(context) }

    var biometricLockEnabled by remember {
        mutableStateOf(VeloSecurePrefs.isAccountsBiometricLockEnabled(context))
    }
    var unlocked by remember { mutableStateOf(!biometricLockEnabled) }
    var verifyingDomain by remember { mutableStateOf<String?>(null) }
    var loginTarget by remember { mutableStateOf<PlatformAccountItem?>(null) }
    var showAddCustomDialog by remember { mutableStateOf(false) }
    var customSiteInput by remember { mutableStateOf("") }
    var importTargetDomain by remember { mutableStateOf<String?>(null) }

    val cookieFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val domain = importTargetDomain
        importTargetDomain = null
        if (uri != null && !domain.isNullOrBlank()) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()?.let { content ->
                        VeloSecurePrefs.setSiteCookies(context, domain, content)
                    } ?: false
                }
                refreshTick++
                onShowMessage(
                    if (ok) "تم استيراد كوكيز $domain بأمان" else "تعذر قراءة ملف الكوكيز"
                )
            }
        }
    }

    LaunchedEffect(biometricLockEnabled) {
        if (biometricLockEnabled && !unlocked) {
            val act = context.findFragmentActivity()
            if (act != null && BiometricAuthHelper.isAvailable(context)) {
                BiometricAuthHelper.authenticate(
                    activity = act,
                    title = "حسابات Velo المحمية",
                    subtitle = "أثبت هويتك للوصول إلى جلسات الحسابات المحفوظة",
                    negativeText = "إلغاء",
                    onSuccess = { unlocked = true },
                    onError = { msg -> onShowMessage(msg) }
                )
            } else {
                unlocked = true
            }
        }
    }

    if (!unlocked) {
        SettingsItemCard(tone = VeloCardTone.Elevated) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
            ) {
                Icon(
                    imageVector = VeloIcons.Privacy,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = str(R.string.accounts_locked_title),
                    style = VeloDS.type.title,
                    color = colors.textPrimary
                )
                VeloButton(
                    text = str(R.string.accounts_unlock_action),
                    leadingIcon = VeloIcons.Privacy,
                    fillWidth = true,
                    onClick = {
                        val act = context.findFragmentActivity()
                        if (act != null && BiometricAuthHelper.isAvailable(context)) {
                            BiometricAuthHelper.authenticate(
                                activity = act,
                                title = "حسابات Velo المحمية",
                                subtitle = "أثبت هويتك لعرض الحسابات",
                                negativeText = "إلغاء",
                                onSuccess = { unlocked = true }
                            )
                        } else {
                            unlocked = true
                        }
                    }
                )
            }
        }
        return
    }

    // Advisory Banner: Secondary Account + YouTube/Google manual import note
    VeloBentoCard(
        tone = VeloCardTone.Elevated,
        neonColor = colors.warning,
        contentPadding = PaddingValues(VeloSpacing.md),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = VeloIcons.Warning,
                contentDescription = null,
                tint = colors.warning,
                modifier = Modifier.size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = str(R.string.accounts_advisory_title),
                    style = VeloDS.type.title,
                    color = colors.textPrimary
                )
                Text(
                    text = str(R.string.accounts_advisory_body),
                    style = VeloDS.type.caption,
                    color = colors.textSecondary
                )
            }
        }
    }

    // Optional Biometric Lock toggle
    SettingsItemCard {
        SettingsSwitchRow(
            title = str(R.string.accounts_biometric_title),
            subtitle = str(R.string.accounts_biometric_sub),
            checked = biometricLockEnabled,
            onCheckedChange = { enabled ->
                biometricLockEnabled = enabled
                VeloSecurePrefs.setAccountsBiometricLockEnabled(context, enabled)
            },
            testTag = "switch_accounts_biometric"
        )
    }

    // Add Custom Site
    VeloButton(
        text = str(R.string.accounts_add_custom),
        leadingIcon = VeloIcons.Add,
        variant = VeloButtonVariant.Secondary,
        fillWidth = true,
        onClick = { showAddCustomDialog = true },
        modifier = Modifier.testTag("accounts_add_custom_button")
    )

    // Platform Cards
    accounts.forEach { item ->
        val (statusText, statusColor) = when (item.status) {
            AccountStatus.SIGNED_IN -> str(R.string.account_status_signed_in) to colors.success
            AccountStatus.EXPIRED -> str(R.string.account_status_expired) to colors.warning
            AccountStatus.SIGNED_OUT -> str(R.string.account_status_signed_out) to colors.textMuted
        }

        SettingsItemCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = VeloDS.type.title,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (item.cookieCount > 0) "${item.domain} • ${item.cookieCount} cookies" else item.domain,
                        style = VeloDS.type.caption,
                        color = colors.textSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(statusColor.copy(alpha = 0.16f))
                        .border(0.75.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(VeloRadii.pill))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusText,
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                        color = statusColor
                    )
                }
            }

            if (!item.supportsEmbeddedLogin) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = str(R.string.accounts_youtube_manual_note),
                    style = VeloDS.type.caption,
                    color = colors.warning
                )
            }

            Spacer(modifier = Modifier.height(VeloSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                if (item.supportsEmbeddedLogin) {
                    VeloButton(
                        text = if (item.status == AccountStatus.SIGNED_OUT) str(R.string.account_sign_in) else str(R.string.account_relogin),
                        leadingIcon = VeloIcons.Public,
                        variant = VeloButtonVariant.Primary,
                        onClick = { loginTarget = item },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("account_signin_${item.domain}")
                    )
                }
                VeloButton(
                    text = str(R.string.account_import_cookies),
                    leadingIcon = VeloIcons.Cookie,
                    variant = VeloButtonVariant.Secondary,
                    onClick = {
                        importTargetDomain = item.domain
                        cookieFilePicker.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (item.status != AccountStatus.SIGNED_OUT) {
                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    VeloButton(
                        text = str(R.string.account_verify_session),
                        leadingIcon = VeloIcons.Refresh,
                        variant = VeloButtonVariant.Ghost,
                        loading = verifyingDomain == item.domain,
                        onClick = {
                            verifyingDomain = item.domain
                            scope.launch {
                                val st = withContext(Dispatchers.IO) {
                                    VeloSecurePrefs.verifyAccountSession(context, item.domain)
                                }
                                verifyingDomain = null
                                refreshTick++
                                onShowMessage(
                                    when (st) {
                                        AccountStatus.SIGNED_IN -> "${item.displayName}: الجلسة صالحة"
                                        AccountStatus.EXPIRED -> "${item.displayName}: الجلسة منتهية"
                                        AccountStatus.SIGNED_OUT -> "${item.displayName}: غير مسجّل"
                                    }
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    VeloButton(
                        text = str(R.string.action_delete),
                        leadingIcon = VeloIcons.Delete,
                        variant = VeloButtonVariant.Destructive,
                        onClick = {
                            VeloSecurePrefs.removeSiteCookies(context, item.domain)
                            refreshTick++
                            onShowMessage("تم مسح جلسة ${item.displayName}")
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showAddCustomDialog) {
        AlertDialog(
            onDismissRequest = { showAddCustomDialog = false },
            containerColor = colors.surface,
            title = {
                Text(
                    text = str(R.string.accounts_add_custom),
                    style = VeloDS.type.title,
                    color = colors.textPrimary
                )
            },
            text = {
                VeloTextField(
                    value = customSiteInput,
                    onValueChange = { customSiteInput = it },
                    placeholder = "example.com",
                    numeric = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val normalized = VeloSecurePrefs.normalizeDomain(customSiteInput)
                        showAddCustomDialog = false
                        customSiteInput = ""
                        if (normalized.isNotBlank()) {
                            loginTarget = PlatformAccountItem(
                                domain = normalized,
                                displayName = normalized,
                                loginUrl = "https://$normalized/",
                                verifyUrl = "https://$normalized/",
                                status = AccountStatus.SIGNED_OUT,
                                cookieCount = 0,
                                updatedAtMs = 0L,
                                isCustom = true
                            )
                        }
                    }
                ) {
                    Text(str(R.string.account_sign_in), color = colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCustomDialog = false }) {
                    Text(str(R.string.action_cancel), color = colors.textSecondary)
                }
            }
        )
    }

    loginTarget?.let { target ->
        SecureAccountWebViewDialog(
            account = target,
            onSaved = { count ->
                loginTarget = null
                refreshTick++
                onShowMessage("تم حفظ جلسة ${target.displayName} ($count ملفات تعريف مشفّرة)")
            },
            onFailed = {
                loginTarget = null
                onShowMessage("لم يتم العثور على كوكيز دخول صالحة لـ ${target.displayName}")
            },
            onDismiss = { loginTarget = null }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SecureAccountWebViewDialog(
    account: PlatformAccountItem,
    onSaved: (Int) -> Unit,
    onFailed: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = VeloDS.colors
    var currentUrl by remember { mutableStateOf(account.loginUrl) }
    var progress by remember { mutableIntStateOf(15) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val hostActivity = context.findFragmentActivity()

        DisposableEffect(dialogWindow, hostActivity) {
            dialogWindow?.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
            hostActivity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            onDispose {
                hostActivity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                runCatching {
                    CookieManager.getInstance().removeSessionCookies(null)
                    webViewRef?.destroy()
                }
            }
        }

        Surface(
            color = colors.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .padding(horizontal = VeloSpacing.sm, vertical = VeloSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(str(R.string.action_cancel), color = colors.textSecondary)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = account.displayName,
                            style = VeloDS.type.title,
                            color = colors.textPrimary
                        )
                        Text(
                            text = str(R.string.accounts_flag_secure_hint),
                            style = VeloDS.type.caption,
                            color = colors.accent
                        )
                    }
                    VeloButton(
                        text = str(R.string.account_save_session),
                        leadingIcon = VeloIcons.Check,
                        onClick = {
                            val cm = CookieManager.getInstance()
                            cm.flush()
                            val cookieHeader = listOf(currentUrl, account.loginUrl, account.verifyUrl)
                                .mapNotNull { cm.getCookie(it)?.takeIf { c -> c.isNotBlank() } }
                                .distinct()
                                .joinToString("; ")
                            val savedCount = VeloSecurePrefs.saveWebViewCookiesAsNetscape(
                                context,
                                account.domain,
                                cookieHeader
                            )
                            cm.removeAllCookies(null)
                            cm.flush()
                            if (savedCount > 0) onSaved(savedCount) else onFailed()
                        },
                        modifier = Modifier.testTag("save_account_cookies_button")
                    )
                }

                if (progress in 1..99) {
                    VeloLinearProgress(progress = progress / 100f)
                }

                AndroidView(
                    factory = { ctx ->
                        val wv = WebView(ctx)
                        val cm = CookieManager.getInstance()
                        cm.removeAllCookies(null)
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(wv, true)
                        wv.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        }
                        wv.webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        wv.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = false

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                CookieManager.getInstance().flush()
                            }
                        }
                        wv.loadUrl(account.loginUrl)
                        webViewRef = wv
                        wv
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
