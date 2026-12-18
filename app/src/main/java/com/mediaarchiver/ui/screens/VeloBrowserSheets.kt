package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.remember
import com.mediaarchiver.R
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.designsystem.VeloEmptyState
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.str

internal enum class BrowserMediaFilter {
    ALL,
    VIDEO,
    AUDIO,
    DOCS
}

@Composable
internal fun BrowserCapturedMediaSheet(
    visible: Boolean,
    items: List<CapturedBrowserMedia>,
    onProbeSize: (CapturedBrowserMedia) -> Unit,
    onDownloadSingle: (CapturedBrowserMedia) -> Unit,
    onDownloadSelected: (List<CapturedBrowserMedia>) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    var activeFilter by remember(visible) { mutableStateOf(BrowserMediaFilter.ALL) }
    val dedupedItems = remember(items) {
        items.distinctBy { it.normalizedKey }
    }
    val filteredItems = remember(dedupedItems, activeFilter) {
        when (activeFilter) {
            BrowserMediaFilter.ALL -> dedupedItems
            BrowserMediaFilter.VIDEO -> dedupedItems.filter {
                it.kind == SniffMediaKind.VIDEO ||
                    it.kind == SniffMediaKind.HLS_MANIFEST ||
                    it.kind == SniffMediaKind.DASH_MANIFEST
            }
            BrowserMediaFilter.AUDIO -> dedupedItems.filter { it.kind == SniffMediaKind.AUDIO }
            BrowserMediaFilter.DOCS -> dedupedItems.filter { it.kind == SniffMediaKind.ARCHIVE_OR_DOC }
        }
    }

    VeloBottomSheet(
        visible = visible,
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = str(R.string.browser_captured_sheet_title, dedupedItems.size),
                    style = VeloDS.type.headline,
                    color = colors.textPrimary
                )
                Text(
                    text = str(R.string.browser_captured_sheet_subtitle),
                    style = VeloDS.type.caption,
                    color = colors.textSecondary
                )
            }
            if (dedupedItems.isNotEmpty()) {
                VeloButton(
                    text = str(R.string.browser_clear_captured),
                    variant = VeloButtonVariant.Ghost,
                    onClick = onClearAll,
                    modifier = Modifier.testTag("browser_clear_captured_button")
                )
            }
        }

        if (dedupedItems.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                VeloChip(
                    label = str(R.string.filter_all),
                    selected = activeFilter == BrowserMediaFilter.ALL,
                    onClick = { activeFilter = BrowserMediaFilter.ALL },
                    modifier = Modifier.testTag("browser_filter_all")
                )
                VeloChip(
                    label = str(R.string.filter_video),
                    selected = activeFilter == BrowserMediaFilter.VIDEO,
                    onClick = { activeFilter = BrowserMediaFilter.VIDEO },
                    modifier = Modifier.testTag("browser_filter_video")
                )
                VeloChip(
                    label = str(R.string.filter_audio),
                    selected = activeFilter == BrowserMediaFilter.AUDIO,
                    onClick = { activeFilter = BrowserMediaFilter.AUDIO },
                    modifier = Modifier.testTag("browser_filter_audio")
                )
                VeloChip(
                    label = str(R.string.browser_filter_docs),
                    selected = activeFilter == BrowserMediaFilter.DOCS,
                    onClick = { activeFilter = BrowserMediaFilter.DOCS },
                    modifier = Modifier.testTag("browser_filter_docs")
                )
            }
        }

        if (filteredItems.isEmpty()) {
            VeloEmptyState(
                icon = VeloIcons.Video,
                title = str(R.string.browser_captured_empty_title),
                subtitle = str(R.string.browser_captured_empty_sub),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                items(filteredItems, key = { it.normalizedKey }) { entry ->
                    CapturedMediaRow(
                        entry = entry,
                        onProbeSize = { onProbeSize(entry) },
                        onDownload = { onDownloadSingle(entry) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                VeloButton(
                    text = str(R.string.action_close),
                    variant = VeloButtonVariant.Secondary,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                VeloButton(
                    text = str(R.string.browser_download_selected, filteredItems.size),
                    leadingIcon = VeloIcons.Capture,
                    variant = VeloButtonVariant.Primary,
                    accentColor = VeloDS.sections.browser.primary,
                    onClick = { onDownloadSelected(filteredItems) },
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("browser_download_all_button")
                )
            }
        }
    }
}

@Composable
private fun CapturedMediaRow(
    entry: CapturedBrowserMedia,
    onProbeSize: () -> Unit,
    onDownload: () -> Unit
) {
    val colors = VeloDS.colors
    val badgeLabel = when (entry.kind) {
        SniffMediaKind.HLS_MANIFEST -> "HLS"
        SniffMediaKind.DASH_MANIFEST -> "DASH"
        SniffMediaKind.VIDEO -> "VIDEO"
        SniffMediaKind.AUDIO -> "AUDIO"
        SniffMediaKind.ARCHIVE_OR_DOC -> "FILE"
    }
    val badgeColor = when (entry.kind) {
        SniffMediaKind.HLS_MANIFEST, SniffMediaKind.DASH_MANIFEST -> colors.accent
        SniffMediaKind.VIDEO -> colors.success
        SniffMediaKind.AUDIO -> colors.warning
        SniffMediaKind.ARCHIVE_OR_DOC -> colors.textSecondary
    }
    val isAdaptive = entry.kind == SniffMediaKind.HLS_MANIFEST || entry.kind == SniffMediaKind.DASH_MANIFEST

    VeloBentoCard(
        tone = VeloCardTone.Elevated,
        neonBorder = false,
        contentPadding = PaddingValues(VeloSpacing.sm),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(VeloRadii.pill))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .border(0.75.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(VeloRadii.pill))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = badgeLabel,
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                    color = badgeColor
                )
            }
            Text(
                text = entry.item.fileName,
                style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = VeloBrowserEngine.redactUrlForDiagnostics(entry.item.url),
            style = VeloDS.type.monoTabular,
            color = colors.textMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val sizeLabel = when {
                isAdaptive -> if (com.mediaarchiver.BuildConfig.ENABLE_YTDLP) str(R.string.browser_routed_ytdlp) else str(R.string.browser_routed_ytdlp)
                entry.probedSizeBytes != null && entry.probedSizeBytes > 0L -> formatBytes(entry.probedSizeBytes)
                entry.probedSizeBytes != null && entry.probedSizeBytes <= 0L -> str(R.string.browser_size_unknown)
                else -> str(R.string.browser_check_size)
            }
            VeloButton(
                text = sizeLabel,
                variant = VeloButtonVariant.Ghost,
                loading = entry.isProbingSize,
                enabled = !isAdaptive && !entry.isProbingSize,
                onClick = onProbeSize,
                modifier = Modifier.weight(1f)
            )
            VeloButton(
                text = str(R.string.action_download),
                leadingIcon = VeloIcons.Capture,
                variant = VeloButtonVariant.Primary,
                accentColor = VeloDS.sections.browser.primary,
                onClick = onDownload,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun BrowserDiagnosticsSheet(
    visible: Boolean,
    activeUserAgent: String,
    desktopMode: Boolean,
    cookieCountsByDomain: Map<String, Int>,
    recentRedactedUrls: List<String>,
    sawBlobStream: Boolean,
    onCopyReport: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val reportText = buildString {
        appendLine("=== Velo Browser Diagnostics ===")
        appendLine("Desktop Mode: $desktopMode")
        appendLine("User-Agent: $activeUserAgent")
        appendLine("Blob MSE Seen: $sawBlobStream")
        appendLine("Cookie Counts (values omitted):")
        if (cookieCountsByDomain.isEmpty()) {
            appendLine("  (none)")
        } else {
            cookieCountsByDomain.forEach { (domain, count) ->
                appendLine("  - $domain: $count cookies")
            }
        }
        appendLine("Last ${recentRedactedUrls.size} Redacted URLs:")
        if (recentRedactedUrls.isEmpty()) {
            appendLine("  (none)")
        } else {
            recentRedactedUrls.forEachIndexed { idx, u ->
                appendLine("  ${idx + 1}. $u")
            }
        }
    }

    VeloBottomSheet(
        visible = visible,
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = VeloIcons.Info,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = str(R.string.browser_diag_title),
                    style = VeloDS.type.headline,
                    color = colors.textPrimary
                )
            }
            VeloButton(
                text = str(R.string.browser_diag_copy),
                leadingIcon = VeloIcons.Copy,
                variant = VeloButtonVariant.Secondary,
                onClick = { onCopyReport(reportText) },
                modifier = Modifier.testTag("browser_copy_diagnostics_button")
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp)
                .clip(RoundedCornerShape(VeloRadii.md))
                .background(colors.surfaceLow)
                .border(0.75.dp, colors.hairline, RoundedCornerShape(VeloRadii.md))
                .verticalScroll(rememberScrollState())
                .padding(VeloSpacing.sm)
        ) {
            Text(
                text = reportText,
                style = VeloDS.type.monoTabular,
                color = colors.textSecondary
            )
        }

        VeloButton(
            text = str(R.string.action_close),
            variant = VeloButtonVariant.Primary,
            accentColor = VeloDS.sections.browser.primary,
            fillWidth = true,
            onClick = onDismiss
        )
    }
}

@Composable
internal fun BrowserPasteCookiesDialog(
    visible: Boolean,
    domainHint: String,
    onSaveCookiesText: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val colors = VeloDS.colors
    var rawText by rememberSaveable(visible) { mutableStateOf("") }

    VeloDialog(
        visible = visible,
        onDismiss = onDismiss,
        title = str(R.string.browser_paste_cookies_title),
        confirmLabel = str(R.string.browser_save_cookies_cta),
        onConfirm = {
            if (rawText.isNotBlank()) {
                onSaveCookiesText(rawText)
            }
        },
        dismissLabel = str(R.string.action_cancel)
    ) {
        Text(
            text = str(R.string.browser_paste_cookies_hint, domainHint),
            style = VeloDS.type.caption,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloButton(
            text = str(R.string.action_paste),
            leadingIcon = VeloIcons.Paste,
            variant = VeloButtonVariant.Secondary,
            fillWidth = true,
            onClick = {
                clipboard.getText()?.text?.takeIf { it.isNotBlank() }?.let { rawText = it }
            }
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloTextField(
            value = rawText,
            onValueChange = { rawText = it },
            placeholder = if (com.mediaarchiver.BuildConfig.IS_PLAY_EDITION) ".archive.org\tTRUE\t/\tTRUE\t..." else ".youtube.com\tTRUE\t/\tTRUE\t...",
            singleLine = false,
            maxLines = 6,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("browser_paste_cookies_input")
        )
    }
}
