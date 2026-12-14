package com.mediaarchiver.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mediaarchiver.R
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.engine.Downloader
import com.mediaarchiver.engine.SniffedMediaItem
import com.mediaarchiver.engine.formatBytes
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
import com.mediaarchiver.ui.theme.str
import java.util.Locale

private val SNIFF_MEDIA_EXTS = setOf(
    "mp4", "m4v", "webm", "mkv", "mov", "avi", "m3u8", "mpd", "ts",
    "mp3", "m4a", "aac", "opus", "flac", "ogg", "wav",
    "jpg", "jpeg", "png", "webp", "gif", "avif",
    "zip", "rar", "7z", "tar", "gz", "pdf", "apk", "apks", "exe", "torrent"
)

private val NOISE_SUBSTRINGS = listOf(
    "favicon", "doubleclick", "googlesyndication", "google-analytics", "googletagmanager",
    "pixel.", "/analytics", "/metrics", "1x1.", "spacer."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewSnifferDialog(
    initialUrl: String,
    onDownloadSniffed: (List<SniffedMediaItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val startUrl = remember(initialUrl) {
        val t = initialUrl.trim()
        when {
            t.startsWith("http://", true) || t.startsWith("https://", true) -> t
            t.contains('.') -> "https://$t"
            else -> "https://www.google.com/"
        }
    }

    var addressInput by remember { mutableStateOf(startUrl) }
    var currentPageUrl by remember { mutableStateOf(startUrl) }
    var desktopMode by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var sawBlobWarning by remember { mutableStateOf(false) }
    var showCapturedSheet by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val capturedItems = remember { mutableStateListOf<SniffedMediaItem>() }
    val selectedUrls = remember { mutableStateListOf<String>() }

    fun recordCandidate(item: SniffedMediaItem) {
        if (item.url.startsWith("blob:", true)) {
            sawBlobWarning = true
            return
        }
        if (!item.url.startsWith("http://", true) && !item.url.startsWith("https://", true)) return
        if (capturedItems.any { it.url == item.url }) return
        capturedItems.add(0, item)
        selectedUrls.add(item.url)
    }

    fun navigateToInput() {
        val raw = addressInput.trim()
        val target = when {
            raw.startsWith("http://", true) || raw.startsWith("https://", true) -> raw
            raw.contains('.') && !raw.contains(' ') -> "https://$raw"
            else -> "https://www.google.com/search?q=${java.net.URLEncoder.encode(raw, "UTF-8")}"
        }
        currentPageUrl = target
        addressInput = target
        webViewRef?.loadUrl(target)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DisposableEffect(Unit) {
            onDispose {
                runCatching { webViewRef?.destroy() }
            }
        }

        Surface(
            color = colors.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Browser Top Bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surface)
                            .padding(horizontal = VeloSpacing.sm, vertical = VeloSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xxs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceHigh)
                                    .clickable(onClick = onDismiss)
                                    .testTag("sniffer_close_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = VeloIcons.Close,
                                    contentDescription = str(R.string.action_cancel),
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            VeloTextField(
                                value = addressInput,
                                onValueChange = { addressInput = it },
                                placeholder = "https://...",
                                numeric = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { navigateToInput() }),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sniffer_url_input")
                            )

                            VeloChip(
                                label = str(R.string.sniffer_desktop_mode),
                                selected = desktopMode,
                                onClick = {
                                    desktopMode = !desktopMode
                                    webViewRef?.let { wv ->
                                        wv.settings.userAgentString = if (desktopMode) {
                                            DirectDownloader.DESKTOP_UA
                                        } else {
                                            Downloader.BROWSER_UA_STRING
                                        }
                                        wv.reload()
                                    }
                                },
                                modifier = Modifier.testTag("sniffer_desktop_toggle")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)) {
                                VeloButton(
                                    text = "◀",
                                    variant = VeloButtonVariant.Ghost,
                                    onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() }
                                )
                                VeloButton(
                                    text = "▶",
                                    variant = VeloButtonVariant.Ghost,
                                    onClick = { if (webViewRef?.canGoForward() == true) webViewRef?.goForward() }
                                )
                                VeloButton(
                                    text = str(R.string.action_retry),
                                    leadingIcon = VeloIcons.Refresh,
                                    variant = VeloButtonVariant.Ghost,
                                    onClick = { webViewRef?.reload() }
                                )
                            }
                            Text(
                                text = if (sawBlobWarning) {
                                    str(R.string.sniffer_blob_notice)
                                } else {
                                    str(R.string.sniffer_hint_bar)
                                },
                                style = VeloDS.type.caption,
                                color = if (sawBlobWarning) colors.warning else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(start = 8.dp)
                            )
                        }
                    }

                    if (loadProgress in 1..99) {
                        VeloLinearProgress(progress = loadProgress / 100f)
                    }

                    SnifferWebViewContainer(
                        startUrl = startUrl,
                        desktopMode = desktopMode,
                        onProgress = { loadProgress = it },
                        onUrlChanged = { newUrl ->
                            currentPageUrl = newUrl
                            addressInput = newUrl
                        },
                        onCandidateCaptured = { item -> recordCandidate(item) },
                        onWebViewCreated = { webViewRef = it },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }

                // Floating Capture Count Badge
                VeloButton(
                    text = str(R.string.sniffer_captured_badge, capturedItems.size),
                    leadingIcon = VeloIcons.Capture,
                    variant = VeloButtonVariant.Primary,
                    onClick = { showCapturedSheet = true },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(VeloSpacing.md)
                        .testTag("sniffer_captured_badge")
                )
            }
        }
    }

    if (showCapturedSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCapturedSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
            ) {
                Text(
                    text = str(R.string.sniffer_sheet_title, capturedItems.size),
                    style = VeloDS.type.headline,
                    color = colors.textPrimary
                )
                Text(
                    text = str(R.string.sniffer_blob_notice),
                    style = VeloDS.type.caption,
                    color = colors.textSecondary
                )

                if (capturedItems.isEmpty()) {
                    Text(
                        text = str(R.string.sniffer_empty_captured),
                        style = VeloDS.type.body,
                        color = colors.textMuted,
                        modifier = Modifier.padding(vertical = VeloSpacing.lg)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        items(capturedItems, key = { it.url }) { item ->
                            val checked = item.url in selectedUrls
                            VeloBentoCard(
                                tone = if (checked) VeloCardTone.Elevated else VeloCardTone.Low,
                                cornerRadius = VeloRadii.md,
                                contentPadding = PaddingValues(VeloSpacing.sm),
                                onClick = {
                                    if (checked) selectedUrls.remove(item.url) else selectedUrls.add(item.url)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            if (isChecked) {
                                                if (item.url !in selectedUrls) selectedUrls.add(item.url)
                                            } else {
                                                selectedUrls.remove(item.url)
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.fileName,
                                            style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sizeInfo = if (item.sizeBytes > 0L) " • ${formatBytes(item.sizeBytes)}" else ""
                                        Text(
                                            text = "${item.mimeType}$sizeInfo",
                                            style = VeloDS.type.caption,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    VeloButton(
                                        text = str(R.string.action_download),
                                        onClick = {
                                            showCapturedSheet = false
                                            onDownloadSniffed(listOf(item))
                                        }
                                    )
                                }
                            }
                        }
                    }

                    val chosen = capturedItems.filter { it.url in selectedUrls }
                    VeloButton(
                        text = str(R.string.sniffer_download_selected, chosen.size),
                        leadingIcon = VeloIcons.Capture,
                        enabled = chosen.isNotEmpty(),
                        fillWidth = true,
                        onClick = {
                            showCapturedSheet = false
                            onDownloadSniffed(chosen)
                        },
                        modifier = Modifier.testTag("sniffer_download_selected")
                    )
                }

                Spacer(modifier = Modifier.height(VeloSpacing.sm))
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SnifferWebViewContainer(
    startUrl: String,
    desktopMode: Boolean,
    onProgress: (Int) -> Unit,
    onUrlChanged: (String) -> Unit,
    onCandidateCaptured: (SniffedMediaItem) -> Unit,
    onWebViewCreated: (WebView) -> Unit,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { ctx ->
            val wv = WebView(ctx)
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(wv, true)
            wv.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = true
                useWideViewPort = true
                loadWithOverviewMode = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                userAgentString = if (desktopMode) DirectDownloader.DESKTOP_UA else Downloader.BROWSER_UA_STRING
            }
            wv.webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    onProgress(newProgress)
                }
            }
            wv.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank()) {
                        onUrlChanged(url)
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (reqUrl.isNotBlank()) {
                        val lower = reqUrl.lowercase(Locale.US)
                        if (lower.startsWith("blob:")) {
                            view?.post {
                                onCandidateCaptured(
                                    SniffedMediaItem(
                                        url = reqUrl,
                                        fileName = "blob_stream",
                                        mimeType = "application/octet-stream"
                                    )
                                )
                            }
                            return null
                        }
                        if (isSniffableMediaUrl(lower)) {
                            val cleanPath = lower.substringBefore('?').substringBefore('#')
                            val ext = cleanPath.substringAfterLast('/', "").substringAfterLast('.', "")
                            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                                ?: inferMimeFromExt(ext)
                            val fileName = DirectDownloader.resolveFileName("", reqUrl, mime)
                            val ua = request?.requestHeaders?.get("User-Agent")
                                ?: if (desktopMode) DirectDownloader.DESKTOP_UA else Downloader.BROWSER_UA_STRING
                            val referer = request?.requestHeaders?.get("Referer")
                                ?: view?.url
                                ?: reqUrl
                            val cookieHeader = runCatching {
                                CookieManager.getInstance().getCookie(reqUrl).orEmpty()
                            }.getOrDefault("")

                            val item = SniffedMediaItem(
                                url = reqUrl,
                                fileName = fileName,
                                mimeType = mime,
                                referer = referer,
                                userAgent = ua,
                                cookieHeader = cookieHeader
                            )
                            view?.post { onCandidateCaptured(item) }
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }
            }
            wv.setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
                val cookieHeader = runCatching {
                    CookieManager.getInstance().getCookie(url).orEmpty()
                }.getOrDefault("")
                val name = DirectDownloader.resolveFileName(contentDisposition.orEmpty(), url, mimetype.orEmpty())
                val item = SniffedMediaItem(
                    url = url,
                    fileName = name,
                    mimeType = mimetype.orEmpty().ifBlank { "application/octet-stream" },
                    referer = wv.url.orEmpty(),
                    userAgent = userAgent.orEmpty().ifBlank { DirectDownloader.DESKTOP_UA },
                    cookieHeader = cookieHeader,
                    sizeBytes = contentLength.coerceAtLeast(0L)
                )
                onCandidateCaptured(item)
            }
            wv.loadUrl(startUrl)
            onWebViewCreated(wv)
            wv
        },
        modifier = modifier
    )
}

private fun isSniffableMediaUrl(lowerUrl: String): Boolean {
    if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return false
    if (NOISE_SUBSTRINGS.any { lowerUrl.contains(it) }) return false
    val cleanPath = lowerUrl.substringBefore('?').substringBefore('#')
    val ext = cleanPath.substringAfterLast('/', "").substringAfterLast('.', "")
    if (ext in SNIFF_MEDIA_EXTS) return true
    return lowerUrl.contains(".m3u8") ||
        lowerUrl.contains(".mpd") ||
        lowerUrl.contains("mime=video") ||
        lowerUrl.contains("mime=audio")
}

private fun inferMimeFromExt(ext: String): String = when (ext.lowercase(Locale.US)) {
    "m3u8" -> "application/x-mpegURL"
    "mpd" -> "application/dash+xml"
    "mp4", "m4v" -> "video/mp4"
    "webm" -> "video/webm"
    "mp3" -> "audio/mpeg"
    "m4a" -> "audio/mp4"
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    "pdf" -> "application/pdf"
    "zip" -> "application/zip"
    "apk" -> "application/vnd.android.package-archive"
    else -> "application/octet-stream"
}
