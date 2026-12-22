package com.mediaarchiver.ui.screens

import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.os.Message
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.mediaarchiver.R
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.engine.SniffedMediaItem
import com.mediaarchiver.engine.cleanUrl
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.security.VeloSecurePrefs.SessionDetectionResult
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference
import android.graphics.Color as AndroidColor

@OptIn(ExperimentalFoundationApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VeloBrowserScreen(
    initialUrl: String,
    targetAccountDomain: String? = null,
    isLoginFocus: Boolean = false,
    onDownloadSniffed: (List<SniffedMediaItem>) -> Unit,
    onDownloadPageYtDlp: (pageUrl: String, pageTitle: String, userAgent: String, cookieHeader: String) -> Unit,
    onMagnetDetected: (String) -> Unit,
    onAccountSaved: (domain: String, count: Int) -> Unit,
    onShowMessage: (String, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findBrowserActivity() }
    val activityContext: Context = activity ?: context
    val localizedContext = LocalLocalizedContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val colors = VeloDS.colors
    val scope = rememberCoroutineScope()
    var barsHidden by remember { mutableStateOf(false) }
    var confirmEntries by remember { mutableStateOf<List<CapturedBrowserMedia>>(emptyList()) }
    val arabicUi = isArabicUi()

    val startUrl = remember(initialUrl) {
        cleanUrl(initialUrl) ?: "https://google.com"
    }
    val cleanMobileUa = remember(activityContext) {
        VeloBrowserEngine.buildCleanMobileUserAgent(activityContext)
    }

    var currentUrl by rememberSaveable { mutableStateOf(startUrl) }
    var urlFieldText by rememberSaveable { mutableStateOf(startUrl) }
    var pageTitle by rememberSaveable { mutableStateOf("") }
    var desktopMode by rememberSaveable { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var mainFrameError by remember { mutableStateOf<String?>(null) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var sawBlobStream by remember { mutableStateOf(false) }
    var sessionSavedThisVisit by remember { mutableStateOf(false) }
    var detectedSession by remember { mutableStateOf<SessionDetectionResult?>(null) }
    var cookieBannerDismissed by remember { mutableStateOf(false) }

    var showCapturedSheet by remember { mutableStateOf(false) }
    var showDiagnosticsSheet by remember { mutableStateOf(false) }
    var showPasteCookiesDialog by remember { mutableStateOf(false) }
    var adBlockEnabled by rememberSaveable { mutableStateOf(true) }
    var blockedAdsCount by remember { mutableIntStateOf(0) }

    var capturedMedia by remember { mutableStateOf<List<CapturedBrowserMedia>>(emptyList()) }
    val capturedByKey = remember { LinkedHashMap<String, CapturedBrowserMedia>() }
    var diagnosticUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var cookieCountsByDomain by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }

    val candidateBuffer = remember { SnifferCandidateBuffer() }
    val currentPageUrlRef = remember { AtomicReference(startUrl) }
    val pageTitleRef = remember { AtomicReference("") }
    var primaryWebView by remember { mutableStateOf<WebView?>(null) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }

    val activeUserAgent = if (desktopMode) DirectDownloader.DESKTOP_UA else cleanMobileUa
    val effectiveAccountTarget = targetAccountDomain?.takeIf { it.isNotBlank() }
        ?: VeloSecurePrefs.canonicalPlatformDomain(currentUrl)
    val showGoogleWarning = remember(currentUrl, targetAccountDomain) {
        VeloSecurePrefs.isGoogleOrYoutubeUrl(currentUrl) ||
            (targetAccountDomain?.contains("youtube", ignoreCase = true) == true)
    }

    fun destroyWebViewSafely(wv: WebView?) {
        if (wv == null) return
        runCatching {
            wv.stopLoading()
            wv.webChromeClient = null
            wv.webViewClient = WebViewClient()
            wv.removeJavascriptInterface("__veloCompat")
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
    }

    fun closePopupWindow() {
        val popup = popupWebView ?: return
        popupWebView = null
        destroyWebViewSafely(popup)
    }

    fun refreshDiagnosticsData() {
        val cm = CookieManager.getInstance()
        val domainsToCheck = LinkedHashSet<String>()
        effectiveAccountTarget.takeIf { it.isNotBlank() }?.let { domainsToCheck.add(it) }
        val host = VeloSecurePrefs.normalizeDomain(currentUrl)
        if (host.isNotBlank()) domainsToCheck.add(host)
        val counts = LinkedHashMap<String, Int>()
        domainsToCheck.forEach { domain ->
            val map = LinkedHashMap<String, String>()
            VeloSecurePrefs.relatedUrlsForDomain(domain, currentUrl).forEach { u ->
                cm.getCookie(u)?.takeIf { it.isNotBlank() }?.let { map[u] = it }
            }
            val result = VeloSecurePrefs.inspectWebViewCookieJar(domain, map)
            counts[domain] = result.cookieCount
        }
        cookieCountsByDomain = counts
    }

    fun saveSessionCookies(explicitTrigger: Boolean, silentAuto: Boolean = false) {
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                val targetKey = targetAccountDomain?.takeIf { it.isNotBlank() } ?: currentUrl
                com.mediaarchiver.engine.CookieSyncBridge.syncWebViewToStore(
                    ctx = activityContext,
                    targetDomainOrUrl = targetKey,
                    currentPageUrl = currentUrl,
                    userAgent = activeUserAgent,
                    requireSessionCookie = true
                )
            }
            if (res.saved) {
                sessionSavedThisVisit = true
                cookieBannerDismissed = true
                onAccountSaved(res.targetDomain, res.cookieCount)
                if (!silentAuto) {
                    onShowMessage(
                        localizedContext.getString(R.string.browser_login_saved, res.targetDomain, res.cookieCount),
                        false
                    )
                }
            } else if (explicitTrigger && !silentAuto) {
                onShowMessage(
                    localizedContext.getString(R.string.browser_login_not_found),
                    true
                )
            }
        }
    }

    LaunchedEffect(effectiveAccountTarget) {
        if (effectiveAccountTarget.isNotBlank()) {
            withContext(Dispatchers.IO) {
                com.mediaarchiver.engine.CookieSyncBridge.syncStoreToWebView(
                    activityContext,
                    effectiveAccountTarget
                )
            }
        }
    }

    val cookieFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val content = withContext(Dispatchers.IO) {
                    runCatching {
                        activityContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                }.orEmpty()
                val defaultDomain = if (com.mediaarchiver.BuildConfig.ENABLE_SOCIAL_RESOLVERS) "youtube.com" else "archive.org"
                val parsed = VeloSecurePrefs.parseAndValidateCookiesInput(content, defaultDomain)
                if (parsed.valid) {
                    val saved = withContext(Dispatchers.IO) {
                        VeloSecurePrefs.setSiteCookies(activityContext, defaultDomain, parsed.netscapeBody)
                    }
                    if (saved) {
                        sessionSavedThisVisit = true
                        onAccountSaved(defaultDomain, parsed.count)
                        onShowMessage(
                            localizedContext.getString(R.string.browser_login_saved, defaultDomain, parsed.count),
                            false
                        )
                    } else {
                        onShowMessage(localizedContext.getString(R.string.settings_cookies_failed), true)
                    }
                } else {
                    onShowMessage(localizedContext.getString(R.string.settings_cookies_failed), true)
                }
            }
        }
    }

    // Optional FLAG_SECURE during dedicated login sessions; restored on dispose.
    DisposableEffect(isLoginFocus, activity) {
        val window = activity?.window
        val hadSecureFlag = if (window != null) {
            (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        } else false
        if (isLoginFocus && window != null && !hadSecureFlag) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (isLoginFocus && window != null && !hadSecureFlag) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    // Lifecycle sync (onPause / onResume / flush + auto-persist cookies on pause & dispose)
    DisposableEffect(lifecycleOwner, primaryWebView, popupWebView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    primaryWebView?.onPause()
                    primaryWebView?.pauseTimers()
                    popupWebView?.onPause()
                    runCatching { CookieManager.getInstance().flush() }
                    if (detectedSession?.hasSessionCookie == true || sessionSavedThisVisit) {
                        saveSessionCookies(explicitTrigger = false, silentAuto = true)
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    primaryWebView?.onResume()
                    primaryWebView?.resumeTimers()
                    popupWebView?.onResume()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { CookieManager.getInstance().flush() }
            if (detectedSession?.hasSessionCookie == true || sessionSavedThisVisit) {
                val targetKey = targetAccountDomain?.takeIf { it.isNotBlank() } ?: currentUrl
                runCatching {
                    com.mediaarchiver.engine.CookieSyncBridge.syncWebViewToStore(
                        ctx = activityContext,
                        targetDomainOrUrl = targetKey,
                        currentPageUrl = currentUrl,
                        userAgent = activeUserAgent,
                        requireSessionCookie = true
                    )
                }
            }
        }
    }

    // Drain sniffer queue at <= 4x/sec (every 250ms) off the WebView interception thread.
    LaunchedEffect(webViewGeneration) {
        while (isActive) {
            delay(250L)
            val batch = candidateBuffer.drainAll()
            if (batch.isNotEmpty()) {
                var changed = false
                val recentList = diagnosticUrls.toMutableList()
                val activeRefUrl = currentPageUrlRef.get()
                val activeRefTitle = pageTitleRef.get()
                batch.forEach { raw ->
                    val redacted = VeloBrowserEngine.redactUrlForDiagnostics(raw.url)
                    if (recentList.lastOrNull() != redacted) {
                        recentList.add(redacted)
                        if (recentList.size > VeloBrowserEngine.MAX_DIAGNOSTIC_URLS) {
                            recentList.removeAt(0)
                        }
                        changed = true
                    }
                    val kind = if (BrowserSitePolicy.ignoresCapture(raw.url, raw.pageUrl.ifBlank { activeRefUrl })) null
                        else VeloBrowserEngine.classifySniffUrl(raw.url, raw.mimeHint)
                    if (kind != null) {
                        val key = VeloBrowserEngine.normalizeDedupeKey(raw.url)
                        if (!capturedByKey.containsKey(key)) {
                            val titleHint = raw.titleHint.ifBlank { activeRefTitle }
                            val fileName = VeloBrowserEngine.deriveDisplayName(raw.url, kind, titleHint)
                            val mime = VeloBrowserEngine.inferMimeType(raw.url, kind, raw.mimeHint)
                            capturedByKey[key] = CapturedBrowserMedia(
                                item = SniffedMediaItem(
                                    url = raw.url,
                                    fileName = fileName,
                                    mimeType = mime,
                                    referer = raw.pageUrl.ifBlank { activeRefUrl }
                                ),
                                kind = kind,
                                normalizedKey = key
                            )
                            changed = true
                        }
                    }
                }
                if (changed) {
                    diagnosticUrls = recentList
                    capturedMedia = VeloBrowserEngine.prioritizeCapturedItems(capturedByKey.values.toList())
                }
            }
        }
    }

    // Poll CookieManager every 1s to auto-detect platform login session cookies (no cookie values stored).
    LaunchedEffect(currentUrl, targetAccountDomain, sessionSavedThisVisit) {
        while (isActive) {
            delay(1000L)
            if (sessionSavedThisVisit) {
                detectedSession = null
                continue
            }
            val result = withContext(Dispatchers.IO) {
                val cm = CookieManager.getInstance()
                val targetKey = targetAccountDomain?.takeIf { it.isNotBlank() } ?: currentUrl
                val urls = VeloSecurePrefs.relatedUrlsForDomain(targetKey, currentUrl)
                val map = LinkedHashMap<String, String>()
                urls.forEach { url ->
                    cm.getCookie(url)?.takeIf { it.isNotBlank() }?.let { map[url] = it }
                }
                VeloSecurePrefs.inspectWebViewCookieJar(targetKey, map)
            }
            detectedSession = if (result.hasSessionCookie) result else null
        }
    }

    fun onMark(mark: BrowserMark) {
        val viaPage = mark.type == "page"
        val page = currentPageUrlRef.get()
        if (!viaPage && BrowserSitePolicy.ignoresCapture(mark.url, page)) return
        confirmEntries = listOf(mark.toCaptured(page, pageTitleRef.get()))
    }

    BackHandler(enabled = !showCapturedSheet && !showDiagnosticsSheet && !showPasteCookiesDialog) {
        val pop = popupWebView
        val main = primaryWebView
        when {
            pop != null && pop.canGoBack() -> pop.goBack()
            pop != null -> closePopupWindow()
            main != null && main.canGoBack() -> main.goBack()
            else -> onBack()
        }
    }

    fun navigateUrl(rawInput: String) {
        focusManager.clearFocus()
        val trimmed = rawInput.trim()
        val normalized = when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            trimmed.startsWith("magnet:", true) -> {
                onMagnetDetected(trimmed)
                return
            }
            else -> "https://$trimmed"
        }
        mainFrameError = null
        currentUrl = normalized
        urlFieldText = normalized
        currentPageUrlRef.set(normalized)
        primaryWebView?.loadUrl(normalized)
    }

    fun enrichItemForEnqueue(entry: CapturedBrowserMedia): SniffedMediaItem {
        val cm = CookieManager.getInstance()
        val pageRef = entry.item.referer.ifBlank { currentUrl }
        val liveCookie = cm.getCookie(entry.item.url).orEmpty()
            .ifBlank { cm.getCookie(pageRef).orEmpty() }
        return entry.item.copy(
            referer = pageRef,
            userAgent = activeUserAgent,
            cookieHeader = liveCookie,
            sizeBytes = entry.probedSizeBytes ?: entry.item.sizeBytes
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = colors.background,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                AnimatedVisibility(
                    visible = !barsHidden,
                    enter = if (VeloDS.reduceMotion) EnterTransition.None else expandVertically(),
                    exit = if (VeloDS.reduceMotion) ExitTransition.None else shrinkVertically()
                ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = VeloSpacing.xs, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (popupWebView != null) {
                                    closePopupWindow()
                                } else {
                                    onBack()
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("browser_close_button")
                        ) {
                            Icon(
                                imageVector = VeloIcons.Close,
                                contentDescription = str(R.string.action_close),
                                tint = colors.textPrimary
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(VeloRadii.sm))
                                .combinedClickable(
                                    onClick = {
                                        refreshDiagnosticsData()
                                        showDiagnosticsSheet = true
                                    },
                                    onLongClick = {
                                        refreshDiagnosticsData()
                                        showDiagnosticsSheet = true
                                    }
                                )
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("browser_header_title")
                        ) {
                            Text(
                                text = pageTitle.ifBlank { effectiveAccountTarget.ifBlank { "Velo Browser" } },
                                style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentUrl,
                                style = VeloDS.type.caption,
                                color = colors.textSecondary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        VeloChip(
                            label = if (localizedContext.resources.configuration.locales[0]?.language == "ar") {
                                if (adBlockEnabled) "حجب الإعلانات ($blockedAdsCount)" else "الإعلانات مفعّلة"
                            } else {
                                if (adBlockEnabled) "Ad blocking ($blockedAdsCount)" else "Ads on"
                            },
                            selected = adBlockEnabled,
                            accentColor = VeloDS.sections.browser.primary,
                            numeric = true,
                            onClick = { adBlockEnabled = !adBlockEnabled },
                            modifier = Modifier.testTag("browser_adblock_toggle")
                        )

                        VeloChip(
                            label = if (desktopMode) str(R.string.browser_mode_desktop) else str(R.string.browser_mode_mobile),
                            selected = desktopMode,
                            accentColor = VeloDS.sections.browser.primary,
                            onClick = {
                                desktopMode = !desktopMode
                                primaryWebView?.let { wv ->
                                    VeloBrowserEngine.configureWebViewSettings(
                                        webView = wv,
                                        desktopMode = desktopMode,
                                        cleanMobileUa = cleanMobileUa
                                    )
                                    wv.reload()
                                }
                            },
                            modifier = Modifier.testTag("browser_desktop_toggle")
                        )

                        IconButton(
                            onClick = {
                                mainFrameError = null
                                primaryWebView?.reload()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("browser_reload_button")
                        ) {
                            Icon(
                                imageVector = VeloIcons.Refresh,
                                contentDescription = str(R.string.browser_retry),
                                tint = colors.textPrimary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = VeloSpacing.sm, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        UrlField(
                            value = urlFieldText,
                            onValueChange = { urlFieldText = it },
                            onGo = { navigateUrl(urlFieldText) },
                            modifier = Modifier.weight(1f).testTag("browser_url_input")
                        )
                    }

                    AnimatedVisibility(visible = showGoogleWarning) {
                        VeloBentoCard(
                            tone = VeloCardTone.Elevated,
                            neonColor = colors.warning,
                            contentPadding = PaddingValues(VeloSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = VeloSpacing.sm, vertical = 4.dp)
                        ) {
                            Text(
                                text = str(R.string.browser_google_warning),
                                style = VeloDS.type.caption,
                                color = colors.warning
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                            ) {
                                VeloButton(
                                    text = str(R.string.account_import_cookies),
                                    leadingIcon = VeloIcons.Cookie,
                                    variant = VeloButtonVariant.Secondary,
                                    onClick = { cookieFilePicker.launch(arrayOf("*/*")) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("browser_import_cookies_file_button")
                                )
                                VeloButton(
                                    text = str(R.string.browser_paste_cookies_action),
                                    leadingIcon = VeloIcons.Paste,
                                    variant = VeloButtonVariant.Secondary,
                                    onClick = { showPasteCookiesDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("browser_paste_cookies_button")
                                )
                            }
                        }
                    }

                    val autoDetected = detectedSession
                    AnimatedVisibility(
                        visible = autoDetected != null && !cookieBannerDismissed && !sessionSavedThisVisit
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.success.copy(alpha = 0.14f))
                                .padding(horizontal = VeloSpacing.sm, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                        ) {
                            Icon(
                                imageVector = VeloIcons.Check,
                                contentDescription = null,
                                tint = colors.success,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = str(
                                    R.string.browser_session_detected_banner,
                                    autoDetected?.domain ?: effectiveAccountTarget
                                ),
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            VeloButton(
                                text = str(R.string.browser_save_now),
                                variant = VeloButtonVariant.Primary,
                                accentColor = VeloDS.sections.browser.primary,
                                onClick = { saveSessionCookies(explicitTrigger = true) },
                                modifier = Modifier.testTag("browser_auto_save_session_button")
                            )
                        }
                    }

                    if (isLoading && loadProgress in 1..99) {
                        VeloLinearProgress(
                            progress = loadProgress / 100f,
                            height = 3.dp,
                            color = colors.accent
                        )
                    } else if (isLoading) {
                        VeloLinearProgress(
                            progress = null,
                            height = 3.dp,
                            color = colors.accent
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colors.hairline.copy(alpha = 0.65f))
                        )
                    }
                }
                }
            },
            bottomBar = {
                AnimatedVisibility(
                    visible = !barsHidden,
                    enter = if (VeloDS.reduceMotion) EnterTransition.None else expandVertically(),
                    exit = if (VeloDS.reduceMotion) ExitTransition.None else shrinkVertically()
                ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .border(0.75.dp, colors.hairline.copy(alpha = 0.55f))
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = VeloSpacing.sm, vertical = VeloSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (sawBlobStream) {
                            str(R.string.browser_blob_hint)
                        } else {
                            str(R.string.browser_play_video_hint)
                        },
                        style = VeloDS.type.caption,
                        color = if (sawBlobStream) colors.warning else colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { primaryWebView?.goBack() },
                            enabled = canGoBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("browser_nav_back")
                        ) {
                            Icon(
                                imageVector = VeloIcons.Back,
                                contentDescription = str(R.string.browser_nav_back_cd),
                                tint = if (canGoBack) colors.textPrimary else colors.textMuted
                            )
                        }
                        IconButton(
                            onClick = { primaryWebView?.goForward() },
                            enabled = canGoForward,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("browser_nav_forward")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = str(R.string.browser_nav_forward_cd),
                                tint = if (canGoForward) colors.textPrimary else colors.textMuted
                            )
                        }

                        VeloButton(
                            text = str(R.string.browser_done_login),
                            leadingIcon = VeloIcons.Check,
                            variant = VeloButtonVariant.Primary,
                            accentColor = VeloDS.sections.browser.primary,
                            onClick = { saveSessionCookies(explicitTrigger = true) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("browser_done_login_button")
                        )

                        VeloButton(
                            text = str(R.string.browser_captured_button, capturedMedia.size),
                            leadingIcon = VeloIcons.Capture,
                            variant = if (capturedMedia.isNotEmpty()) VeloButtonVariant.Secondary else VeloButtonVariant.Ghost,
                            onClick = { showCapturedSheet = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("browser_captured_button")
                        )
                    }

                    VeloButton(
                        text = str(R.string.browser_download_page_ytdlp),
                        leadingIcon = VeloIcons.Bolt,
                        variant = VeloButtonVariant.Secondary,
                        fillWidth = true,
                        onClick = {
                            if (detectedSession?.hasSessionCookie == true) {
                                saveSessionCookies(explicitTrigger = false, silentAuto = true)
                            }
                            val pageUrl = currentUrl
                            val title = pageTitle.ifBlank { pageUrl }
                            val cm = CookieManager.getInstance()
                            cm.flush()
                            val cookieHeader = cm.getCookie(pageUrl).orEmpty()
                            onDownloadPageYtDlp(pageUrl, title, activeUserAgent, cookieHeader)
                        },
                        modifier = Modifier.testTag("browser_ytdlp_page_button")
                    )
                }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(Color.White)
            ) {
                key(webViewGeneration) {
                    DisposableEffect(webViewGeneration) {
                        onDispose {
                            closePopupWindow()
                            val main = primaryWebView
                            primaryWebView = null
                            destroyWebViewSafely(main)
                        }
                    }

                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            // Crash guard: some devices/emulators have no working
                            // WebView provider; never let creation crash the app.
                            val created = runCatching { WebView(activityContext) }.getOrNull()
                            if (created == null) {
                                android.widget.TextView(activityContext).apply {
                                    text = localizedContext.getString(R.string.browser_error_generic)
                                    setPadding(48, 48, 48, 48)
                                }
                            } else {
                            val wv = created.apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(AndroidColor.WHITE)
                                setOnScrollChangeListener { _, _, y, _, oldY ->
                                    if (y - oldY > 12 && y > 80) barsHidden = true
                                    else if (oldY - y > 12 || y == 0) barsHidden = false
                                }
                            }
                            VeloBrowserEngine.configureWebViewSettings(
                                webView = wv,
                                desktopMode = desktopMode,
                                cleanMobileUa = cleanMobileUa
                            )

                            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                                runCatching {
                                    WebViewCompat.addDocumentStartJavaScript(
                                        wv,
                                        VeloBrowserEngine.SNIFFER_HOOK_JS + "\n" +
                                            BrowserMarkers.script(BrowserSitePolicy.SITE_MODE_JS),
                                        setOf("*")
                                    )
                                }
                            }
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                                runCatching {
                                    WebViewCompat.addWebMessageListener(
                                        wv,
                                        "__veloBridge",
                                        setOf("*")
                                    ) { _, message, _, _, _ ->
                                        val data = message.data.orEmpty()
                                        val mark = BrowserMarkers.parse(data)
                                        if (mark != null) {
                                            onMark(mark)
                                            return@addWebMessageListener
                                        }
                                        val (cand, isBlob) = VeloBrowserEngine.parseBridgePayload(data)
                                        if (isBlob) sawBlobStream = true
                                        else if (cand != null) candidateBuffer.offer(cand)
                                    }
                                }
                            }
                            wv.addJavascriptInterface(
                                VeloSnifferJsBridge(
                                    onCandidate = { cand -> candidateBuffer.offer(cand) },
                                    onBlobSeen = { sawBlobStream = true },
                                    onMark = { mark -> wv.post { onMark(mark) } }
                                ),
                                "__veloCompat"
                            )

                            // Downloads started by the page itself (buttons, attachments).
                            wv.setDownloadListener { url, _, disposition, mime, length ->
                                confirmEntries = listOf(
                                    pageStartedDownload(url, disposition, mime, length, currentPageUrlRef.get())
                                )
                            }

                            wv.webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                    isLoading = newProgress in 1..99
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) {
                                        pageTitle = title
                                        pageTitleRef.set(title)
                                    }
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?
                                ): Boolean {
                                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                    val popup = runCatching { WebView(activityContext) }.getOrNull()
                                        ?: return false
                                    popup.apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        setBackgroundColor(AndroidColor.WHITE)
                                    }
                                    VeloBrowserEngine.configureWebViewSettings(
                                        webView = popup,
                                        desktopMode = desktopMode,
                                        cleanMobileUa = cleanMobileUa,
                                        isPopup = true
                                    )
                                    popup.webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            pView: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val target = request?.url?.toString()
                                            return when (VeloBrowserEngine.routeUrl(target)) {
                                                UrlRouteDecision.LOAD_IN_WEBVIEW -> false
                                                UrlRouteDecision.SEND_MAGNET_TO_VELO -> {
                                                    if (!target.isNullOrBlank()) onMagnetDetected(target)
                                                    true
                                                }
                                                UrlRouteDecision.IGNORE_SAFELY -> true
                                            }
                                        }

                                        override fun onPageFinished(pView: WebView?, url: String?) {
                                            runCatching { CookieManager.getInstance().flush() }
                                        }
                                    }
                                    popup.webChromeClient = object : WebChromeClient() {
                                        override fun onCloseWindow(window: WebView?) {
                                            closePopupWindow()
                                        }
                                    }
                                    closePopupWindow()
                                    popupWebView = popup
                                    transport.webView = popup
                                    resultMsg.sendToTarget()
                                    return true
                                }

                                override fun onCloseWindow(window: WebView?) {
                                    closePopupWindow()
                                }
                            }

                            wv.webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): android.webkit.WebResourceResponse? {
                                    val reqUrl = request?.url?.toString() ?: return null
                                    if (adBlockEnabled) {
                                        val pageHost = VeloSecurePrefs.normalizeDomain(currentPageUrlRef.get())
                                        if (BrowserAdBlockFilter.isBlockedRequest(reqUrl, pageHost)) {
                                            blockedAdsCount++
                                            return BrowserAdBlockFilter.emptyBlockedResponse()
                                        }
                                    }
                                    if (VeloBrowserEngine.classifySniffUrl(reqUrl) != null) {
                                        candidateBuffer.offer(
                                            RawSniffCandidate(
                                                url = reqUrl,
                                                pageUrl = currentPageUrlRef.get()
                                            )
                                        )
                                    }
                                    return null
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val target = request?.url?.toString()
                                    return when (VeloBrowserEngine.routeUrl(target)) {
                                        UrlRouteDecision.LOAD_IN_WEBVIEW -> {
                                            mainFrameError = null
                                            false
                                        }
                                        UrlRouteDecision.SEND_MAGNET_TO_VELO -> {
                                            if (!target.isNullOrBlank()) onMagnetDetected(target)
                                            true
                                        }
                                        UrlRouteDecision.IGNORE_SAFELY -> true
                                    }
                                }

                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: android.graphics.Bitmap?
                                ) {
                                    mainFrameError = null
                                    isLoading = true
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        urlFieldText = url
                                        currentPageUrlRef.set(url)
                                    }
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                    view?.evaluateJavascript(VeloBrowserEngine.SNIFFER_HOOK_JS, null)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    loadProgress = 100
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        urlFieldText = url
                                        currentPageUrlRef.set(url)
                                    }
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                    runCatching { CookieManager.getInstance().flush() }
                                    view?.evaluateJavascript(VeloBrowserEngine.SNIFFER_HOOK_JS, null)
                                    view?.evaluateJavascript(BrowserMarkers.script(BrowserSitePolicy.SITE_MODE_JS), null)
                                }

                                // Single-page sites change the address without a page load.
                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    if (url.isNullOrBlank() || !url.startsWith("http")) return
                                    currentUrl = url
                                    urlFieldText = url
                                    currentPageUrlRef.set(url)
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        mainFrameError = error?.description?.toString()?.ifBlank { null }
                                            ?: localizedContext.getString(R.string.browser_error_generic)
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: android.webkit.RenderProcessGoneDetail?
                                ): Boolean {
                                    if (view == popupWebView) {
                                        closePopupWindow()
                                        return true
                                    }
                                    val failedView = primaryWebView
                                    primaryWebView = null
                                    destroyWebViewSafely(failedView)
                                    webViewGeneration++
                                    return true
                                }
                            }

                            primaryWebView = wv
                            runCatching { wv.loadUrl(currentUrl) }
                            wv
                            }
                        }
                    )
                }

                // OAuth Popup WebView overlay when onCreateWindow creates a child WebView
                val activePopup = popupWebView
                if (activePopup != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surface)
                                .border(0.75.dp, colors.hairline)
                                .padding(horizontal = VeloSpacing.sm, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = str(R.string.browser_oauth_popup_title),
                                style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            IconButton(
                                onClick = { closePopupWindow() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("browser_close_popup_button")
                            ) {
                                Icon(
                                    imageVector = VeloIcons.Close,
                                    contentDescription = str(R.string.action_close),
                                    tint = colors.textPrimary
                                )
                            }
                        }
                        key(activePopup) {
                            AndroidView(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                factory = { activePopup }
                            )
                        }
                    }
                }

                // Main-frame error overlay (never leaves the user stuck on a blank screen)
                val errText = mainFrameError
                if (errText != null && activePopup == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.background)
                            .padding(VeloSpacing.lg),
                        contentAlignment = Alignment.Center
                    ) {
                        VeloBentoCard(
                            tone = VeloCardTone.Elevated,
                            neonColor = colors.danger,
                            contentPadding = PaddingValues(VeloSpacing.lg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = VeloIcons.Warning,
                                contentDescription = null,
                                tint = colors.danger,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(VeloSpacing.xs))
                            Text(
                                text = str(R.string.browser_error_title),
                                style = VeloDS.type.headline,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = errText,
                                style = VeloDS.type.body,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(VeloSpacing.md))
                            VeloButton(
                                text = str(R.string.browser_retry),
                                leadingIcon = VeloIcons.Refresh,
                                variant = VeloButtonVariant.Primary,
                                accentColor = VeloDS.sections.browser.primary,
                                fillWidth = true,
                                onClick = {
                                    mainFrameError = null
                                    primaryWebView?.reload() ?: primaryWebView?.loadUrl(currentUrl)
                                },
                                modifier = Modifier.testTag("browser_error_retry_button")
                            )
                        }
                    }
                }
            }
        }
        if (barsHidden) {
            VeloButton(
                text = if (arabicUi) "إظهار الأشرطة" else "Show bars",
                variant = VeloButtonVariant.Secondary,
                compact = true,
                onClick = { barsHidden = false },
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
            )
        }


        if (confirmEntries.isNotEmpty()) {
            ConfirmCaptureDialog(
                entries = confirmEntries,
                onClose = { confirmEntries = emptyList() },
                onConfirm = {
                    val chosen = confirmEntries
                    confirmEntries = emptyList()
                    showCapturedSheet = false
                    val pageTitle = (popupWebView ?: primaryWebView)?.title.orEmpty()
                    val paged = chosen.firstOrNull { it.viaPage }
                    if (paged != null) {
                        if (detectedSession?.hasSessionCookie == true) {
                            saveSessionCookies(explicitTrigger = false, silentAuto = true)
                        }
                        val cm = CookieManager.getInstance()
                        cm.flush()
                        onDownloadPageYtDlp(
                            paged.item.url,
                            paged.item.fileName.ifBlank { pageTitle },
                            activeUserAgent,
                            cm.getCookie(paged.item.url).orEmpty()
                        )
                        return@ConfirmCaptureDialog
                    }
                    val named = chosen.filter { it.keepName }.map { it.item.url }.toSet()
                    val items = chosen.map { enrichItemForEnqueue(it) }
                    scope.launch {
                        val checked = withContext(Dispatchers.IO) {
                            items.map { it to preflight(it.url, it.referer, it.userAgent, it.cookieHeader, arabicUi) }
                        }
                        val good = checked.filter { it.second == null }.map { (item, _) ->
                            val ext = item.fileName.substringAfterLast('.', "")
                            if (item.url in named || pageTitle.isBlank() || ext.isBlank() || ext.length > 5) item
                            else item.copy(fileName = pageTitle.take(80).replace(Regex("[\\\\/:*?\"<>|]"), " ") + "." + ext)
                        }
                        checked.firstNotNullOfOrNull { it.second }?.let { onShowMessage(it, true) }
                        if (good.isNotEmpty()) onDownloadSniffed(good)
                    }
                }
            )
        }
        BrowserCapturedMediaSheet(
            visible = showCapturedSheet,
            items = capturedMedia,
            onProbeSize = { target ->
                capturedByKey[target.normalizedKey]?.let { current ->
                    capturedByKey[target.normalizedKey] = current.copy(isProbingSize = true)
                    capturedMedia = VeloBrowserEngine.prioritizeCapturedItems(capturedByKey.values.toList())
                }
                scope.launch {
                    val cookieHeader = withContext(Dispatchers.IO) {
                        val cm = CookieManager.getInstance()
                        cm.getCookie(target.item.url).orEmpty()
                            .ifBlank { cm.getCookie(currentUrl).orEmpty() }
                    }
                    val size = VeloBrowserEngine.probeSniffedSize(
                        url = target.item.url,
                        referer = target.item.referer.ifBlank { currentUrl },
                        userAgent = activeUserAgent,
                        cookieHeader = cookieHeader
                    )
                    capturedByKey[target.normalizedKey]?.let { current ->
                        capturedByKey[target.normalizedKey] = current.copy(
                            probedSizeBytes = size,
                            isProbingSize = false
                        )
                        capturedMedia = VeloBrowserEngine.prioritizeCapturedItems(capturedByKey.values.toList())
                    }
                }
            },
            onDownloadSingle = { entry -> confirmEntries = listOf(entry) },
                onDownloadSelected = { selected -> confirmEntries = selected.toList() },
                onClearAll = {
                candidateBuffer.clear()
                capturedByKey.clear()
                capturedMedia = emptyList()
            },
            onDismiss = { showCapturedSheet = false }
        )

        BrowserDiagnosticsSheet(
            visible = showDiagnosticsSheet,
            activeUserAgent = activeUserAgent,
            desktopMode = desktopMode,
            cookieCountsByDomain = cookieCountsByDomain,
            recentRedactedUrls = diagnosticUrls,
            sawBlobStream = sawBlobStream,
            onCopyReport = { text ->
                clipboard.setText(AnnotatedString(text))
                onShowMessage(localizedContext.getString(R.string.browser_diag_copied), false)
            },
            onDismiss = { showDiagnosticsSheet = false }
        )

        val defaultCookieDomain = if (com.mediaarchiver.BuildConfig.ENABLE_SOCIAL_RESOLVERS) "youtube.com" else "archive.org"
        BrowserPasteCookiesDialog(
            visible = showPasteCookiesDialog,
            domainHint = effectiveAccountTarget.ifBlank { defaultCookieDomain },
            onSaveCookiesText = { raw ->
                showPasteCookiesDialog = false
                scope.launch {
                    val domain = if (showGoogleWarning) defaultCookieDomain else effectiveAccountTarget.ifBlank { defaultCookieDomain }
                    val parsed = VeloSecurePrefs.parseAndValidateCookiesInput(raw, domain)
                    if (parsed.valid) {
                        val saved = withContext(Dispatchers.IO) {
                            VeloSecurePrefs.setSiteCookies(activityContext, domain, parsed.netscapeBody)
                        }
                        if (saved) {
                            sessionSavedThisVisit = true
                            onAccountSaved(domain, parsed.count)
                            onShowMessage(
                                localizedContext.getString(R.string.browser_login_saved, domain, parsed.count),
                                false
                            )
                        } else {
                            onShowMessage(localizedContext.getString(R.string.settings_cookies_failed), true)
                        }
                    } else {
                        onShowMessage(localizedContext.getString(R.string.settings_cookies_failed), true)
                    }
                }
            },
            onDismiss = { showPasteCookiesDialog = false }
        )
    }
}

private tailrec fun Context.findBrowserActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findBrowserActivity()
    else -> null
}
