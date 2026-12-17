package com.mediaarchiver.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.engine.QualityOption
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.engine.qualityLabel
import com.mediaarchiver.ui.components.VeloBrandHeader
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSegmentItem
import com.mediaarchiver.ui.designsystem.VeloSegmentedControl
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.CaptureEffect
import com.mediaarchiver.ui.viewmodel.CaptureUiState
import com.mediaarchiver.ui.viewmodel.CaptureViewModel
import com.mediaarchiver.ui.viewmodel.InspectUi

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaptureScreen(
    state: CaptureUiState,
    viewModel: CaptureViewModel,
    isActiveDownloading: Boolean,
    activeCount: Int,
    onToggleLanguageQuick: () -> Unit,
    onDownloadStarted: (Boolean) -> Unit,
    onShowMessage: (String, Boolean) -> Unit,
    onNavigateToAccounts: () -> Unit = {},
    onOpenBrowser: (String) -> Unit = {},
    onOpenGlobalSearch: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val localizedContext = LocalLocalizedContext.current
    val colors = VeloDS.colors

    var showAdvancedSheet by rememberSaveable { mutableStateOf(false) }
    var showPlatformsSheet by rememberSaveable { mutableStateOf(false) }
    var showSubscribeDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val text = clipboard.getText()?.text
        viewModel.checkClipboardCandidate(text)
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is CaptureEffect.ShowFeedback -> {
                    val msg = when {
                        effect.key == "invalid_url" -> localizedContext.getString(R.string.status_invalid_url)
                        effect.key == "check_clip" -> localizedContext.getString(R.string.status_check_clip)
                        effect.key == "shared" -> localizedContext.getString(R.string.status_shared_received)
                        effect.key == "queued_one" -> localizedContext.getString(R.string.status_added_to_queue)
                        effect.key == "subscribed" -> localizedContext.getString(R.string.sub_added_toast)
                        effect.key == "batch_all_duplicates" -> localizedContext.getString(R.string.capture_batch_all_duplicates)
                        effect.key.startsWith("queued_batch:") -> {
                            val c = effect.key.substringAfter(":").toIntOrNull() ?: 0
                            localizedContext.getString(R.string.status_playlist_queued, c)
                        }
                        else -> ""
                    }
                    if (msg.isNotBlank()) {
                        onShowMessage(msg, effect.isError)
                    }
                }
                is CaptureEffect.DownloadEnqueued -> {
                    onDownloadStarted(effect.goToQueue)
                }
            }
        }
    }

    val info = (state.inspect as? InspectUi.Ready)?.info
    val durationSec = info?.durationSec ?: 0
    val clipCheck = viewModel.validateClip(durationSec)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
        ) {
            // Scrollable Focused Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
            ) {
                VeloBrandHeader(
                    isActiveDownloading = isActiveDownloading,
                    activeCount = activeCount,
                    modifier = Modifier.fillMaxWidth(),
                    trailingContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = onOpenGlobalSearch,
                                modifier = Modifier.testTag("global_search_button")
                            ) {
                                Icon(
                                    imageVector = VeloIcons.Search,
                                    contentDescription = str(R.string.global_search_title),
                                    tint = colors.textPrimary
                                )
                            }
                            VeloChip(
                                label = "AR / EN",
                                selected = false,
                                onClick = onToggleLanguageQuick,
                                numeric = true,
                                modifier = Modifier.testTag("quick_lang_toggle")
                            )
                        }
                    }
                )

                val isArabicUi = localizedContext.resources.configuration.locales[0]?.language == "ar"
                if (state.urlInput.isBlank() && state.inspect is InspectUi.Idle) {
                    HomeStatsSummaryStrip(
                        activeCount = state.homeStatsActive,
                        libraryCount = state.homeStatsLibraryCount,
                        totalBytes = state.homeStatsTotalBytes
                    )
                    ProfileQuickSelectorRow(
                        profiles = state.presetProfiles,
                        selectedProfileId = state.selectedProfileId,
                        isArabic = isArabicUi,
                        onSelect = viewModel::selectPresetProfile
                    )
                }

                AnimatedVisibility(visible = state.clipboardCandidate != null) {
                    state.clipboardCandidate?.let { candidate ->
                        ClipboardSuggestionBanner(
                            candidate = candidate,
                            onAccept = viewModel::acceptClipboardCandidate,
                            onDismiss = viewModel::dismissClipboardCandidate
                        )
                    }
                }

                // Main Link + Mode Card
                VeloBentoCard(
                    tone = VeloCardTone.Default,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    VeloTextField(
                        value = state.urlInput,
                        onValueChange = viewModel::onUrlChanged,
                        label = str(R.string.capture_url_label),
                        placeholder = str(R.string.capture_url_placeholder),
                        leadingIcon = VeloIcons.Link,
                        singleLine = false,
                        maxLines = 4,
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (state.urlInput.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable { viewModel.clearUrl() }
                                            .testTag("clear_url_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = VeloIcons.Close,
                                            contentDescription = str(R.string.action_clear),
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val pasted = clipboard.getText()?.text
                                            if (!pasted.isNullOrBlank()) {
                                                viewModel.onUrlChanged(pasted)
                                            }
                                        }
                                        .testTag("paste_url_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = VeloIcons.Paste,
                                        contentDescription = str(R.string.action_paste),
                                        tint = colors.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("url_input_field")
                    )

                    Spacer(modifier = Modifier.height(VeloSpacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VeloChip(
                            label = str(R.string.action_webview_sniffer),
                            selected = false,
                            leadingIcon = VeloIcons.Public,
                            onClick = {
                                viewModel.dismissSnifferPrompt()
                                onOpenBrowser(com.mediaarchiver.engine.cleanUrl(state.urlInput) ?: "https://google.com")
                            },
                            modifier = Modifier.testTag("open_webview_sniffer_button")
                        )
                        if (state.urlInput.isNotBlank() &&
                            state.inspect !is InspectUi.DirectReady &&
                            state.inspect !is InspectUi.TorrentReady
                        ) {
                            VeloChip(
                                label = str(R.string.action_force_direct),
                                selected = false,
                                leadingIcon = VeloIcons.Bolt,
                                onClick = viewModel::forceDirectDownload,
                                modifier = Modifier.testTag("force_direct_download_button")
                            )
                        }
                    }

                    if (state.urlInput.isNotBlank()) {
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))
                        CategoryOverrideStrip(
                            detectedCategory = state.detectedCategory,
                            manualOverride = state.manualCategoryOverride,
                            onSelectOverride = viewModel::setCategoryOverride
                        )
                    }

                    val isNonYtFlow = state.inspect is InspectUi.DirectReady ||
                        state.inspect is InspectUi.PageMediaReady ||
                        state.inspect is InspectUi.TorrentReady
                    if (!isNonYtFlow) {
                        Spacer(modifier = Modifier.height(VeloSpacing.sm))

                        VeloSegmentedControl(
                            items = listOf(
                                VeloSegmentItem(false, str(R.string.mode_video), "mode_video_chip"),
                                VeloSegmentItem(true, str(R.string.mode_audio), "mode_audio_chip")
                            ),
                            selected = state.audioOnly,
                            onSelect = viewModel::setAudioOnly
                        )
                    }
                }

                if (state.batchUrls.size > 1) {
                    BatchLinksBanner(
                        count = state.batchUrls.size,
                        onQueueAll = { viewModel.enqueueBatchLinks(prioritize = false) }
                    )
                }

                // Inspection State Area
                when (val inspect = state.inspect) {
                    is InspectUi.Idle -> {
                        if (state.urlInput.isBlank()) {
                            CaptureRecentsCard(
                                recentLinks = state.recentLinks,
                                onSelectRecent = viewModel::selectRecentLink,
                                onClearRecents = viewModel::clearRecentLinks,
                                onOpenPlatforms = { showPlatformsSheet = true }
                            )
                        }
                    }

                    is InspectUi.Loading -> {
                        CaptureSkeletonCard(earlyMeta = state.earlyMeta)
                    }

                    is InspectUi.Failed -> {
                        VeloBentoCard(
                            tone = VeloCardTone.Low,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = VeloIcons.Warning,
                                    contentDescription = null,
                                    tint = colors.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = str(R.string.inspect_failed_fallback, state.selectedHeight),
                                    style = VeloDS.type.body,
                                    color = colors.warning
                                )
                            }
                            if (inspect.reason.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = inspect.reason,
                                    style = VeloDS.type.caption,
                                    color = colors.textSecondary,
                                    maxLines = 5,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                            ) {
                                VeloButton(
                                    text = str(R.string.action_force_direct),
                                    leadingIcon = VeloIcons.Bolt,
                                    variant = VeloButtonVariant.Secondary,
                                    onClick = viewModel::forceDirectDownload,
                                    modifier = Modifier.weight(1f)
                                )
                                VeloButton(
                                    text = str(R.string.action_webview_sniffer),
                                    leadingIcon = VeloIcons.Public,
                                    variant = VeloButtonVariant.Secondary,
                                    onClick = {
                                        viewModel.dismissSnifferPrompt()
                                        onOpenBrowser(com.mediaarchiver.engine.cleanUrl(state.urlInput) ?: "https://google.com")
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (inspect.traceReport.isNotBlank()) {
                            ResolutionTraceCard(
                                traceReport = inspect.traceReport,
                                onCopyTrace = {
                                    clipboard.setText(AnnotatedString(inspect.traceReport))
                                    onShowMessage(localizedContext.getString(R.string.copied_to_clipboard), false)
                                }
                            )
                        }
                    }

                    is InspectUi.Ready -> {
                        MediaPreviewBentoCard(info = inspect.info)

                        if (inspect.info.isPlaylist) {
                            PlaylistSelectionBentoCard(
                                info = inspect.info,
                                selectedIds = state.selectedPlaylistIds,
                                perVideoMode = state.playlistPerVideoMode,
                                itemQualities = state.playlistItemQualities,
                                globalHeight = state.selectedHeight,
                                globalAudioOnly = state.audioOnly,
                                audioFormatLabel = state.audioFormat.label,
                                onSetPerVideoMode = viewModel::setPlaylistPerVideoMode,
                                onSetItemQuality = viewModel::setPlaylistItemQuality,
                                onToggle = viewModel::togglePlaylistItem,
                                onSelectAll = viewModel::selectAllPlaylist,
                                onSubscribe = { showSubscribeDialog = true }
                            )
                        }
                        if (state.currentTraceReport.isNotBlank()) {
                            ResolutionTraceCard(
                                traceReport = state.currentTraceReport,
                                onCopyTrace = {
                                    clipboard.setText(AnnotatedString(state.currentTraceReport))
                                    onShowMessage(localizedContext.getString(R.string.copied_to_clipboard), false)
                                }
                            )
                        }
                    }

                    is InspectUi.DirectReady -> {
                        DirectFilePreviewBentoCard(
                            file = inspect.file,
                            selectedCategory = state.manualCategoryOverride ?: state.detectedCategory
                        )
                        if (state.currentTraceReport.isNotBlank()) {
                            ResolutionTraceCard(
                                traceReport = state.currentTraceReport,
                                onCopyTrace = {
                                    clipboard.setText(AnnotatedString(state.currentTraceReport))
                                    onShowMessage(localizedContext.getString(R.string.copied_to_clipboard), false)
                                }
                            )
                        }
                    }

                    is InspectUi.PageMediaReady -> {
                        PageMediaPickerBentoCard(
                            state = inspect,
                            onToggleItem = viewModel::toggleScrapedItem,
                            onToggleShowSmallIcons = viewModel::toggleShowSmallIcons,
                            onSelectAll = viewModel::selectAllScraped
                        )
                        if (state.currentTraceReport.isNotBlank()) {
                            ResolutionTraceCard(
                                traceReport = state.currentTraceReport,
                                onCopyTrace = {
                                    clipboard.setText(AnnotatedString(state.currentTraceReport))
                                    onShowMessage(localizedContext.getString(R.string.copied_to_clipboard), false)
                                }
                            )
                        }
                    }

                    is InspectUi.TorrentReady -> {
                        TorrentInspectCard(
                            state = inspect,
                            onToggleFile = viewModel::toggleTorrentFile,
                            onSelectAll = viewModel::selectAllTorrentFiles,
                            onToggleSequential = viewModel::setTorrentSequential
                        )
                        if (state.currentTraceReport.isNotBlank()) {
                            ResolutionTraceCard(
                                traceReport = state.currentTraceReport,
                                onCopyTrace = {
                                    clipboard.setText(AnnotatedString(state.currentTraceReport))
                                    onShowMessage(localizedContext.getString(R.string.copied_to_clipboard), false)
                                }
                            )
                        }
                    }
                }

                if (state.inspect is InspectUi.Ready ||
                    state.inspect is InspectUi.DirectReady ||
                    state.inspect is InspectUi.PageMediaReady
                ) {
                    InlineFilenameTemplateStrip(
                        templateValue = state.taskFilenameTemplate,
                        onTemplateChange = viewModel::onTaskFilenameTemplateChange
                    )
                }

                // Smart Quality Recommendation Banner
                val isYtDlpFlow = state.inspect !is InspectUi.DirectReady &&
                    state.inspect !is InspectUi.PageMediaReady &&
                    state.inspect !is InspectUi.TorrentReady
                if (isYtDlpFlow && !state.audioOnly && state.smartAdvice != null) {
                    SmartQualityBanner(
                        advice = state.smartAdvice,
                        selectedHeight = state.selectedHeight,
                        onApply = viewModel::applySmartRecommendation
                    )
                }

                // Quality / Audio Format Card
                if (isYtDlpFlow && state.audioOnly) {
                    VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = str(R.string.audio_format_title),
                            style = VeloDS.type.title,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                        ) {
                            AudioFormat.entries.forEach { fmt ->
                                val sizeHint = if (info != null && info.audioBytes > 0 && fmt == AudioFormat.M4A) {
                                    " • ${formatBytes(info.audioBytes)}"
                                } else ""
                                VeloChip(
                                    label = fmt.label + sizeHint,
                                    selected = state.audioFormat == fmt,
                                    onClick = { viewModel.setAudioFormat(fmt) },
                                    numeric = true,
                                    modifier = Modifier.testTag("audio_fmt_${fmt.ext}")
                                )
                            }
                        }
                    }
                } else if (isYtDlpFlow && info != null && !(info.isPlaylist && state.playlistPerVideoMode)) {
                    VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (info.isPlaylist) str(R.string.playlist_global_quality_title)
                            else str(R.string.quality_title),
                            style = VeloDS.type.title,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))
                        val displayQualities = if (info.qualities.isNotEmpty()) {
                            info.qualities
                        } else if (info.isPlaylist) {
                            listOf(2160, 1440, 1080, 720, 480, 360).map { QualityOption(height = it) }
                        } else {
                            emptyList()
                        }
                        if (displayQualities.isEmpty()) {
                            Text(
                                text = str(R.string.no_video_qualities),
                                style = VeloDS.type.caption,
                                color = colors.textSecondary
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                            ) {
                                displayQualities.forEach { q ->
                                    val sizeHint = if (q.bytes > 0) " • ${formatBytes(q.bytes)}" else ""
                                    val isSelected = if (state.selectedQualityUrl.isNotBlank() && q.streamUrl.isNotBlank()) {
                                        state.selectedQualityUrl == q.streamUrl
                                    } else {
                                        state.selectedHeight == q.height
                                    }
                                    val chipTag = if (displayQualities.count { it.height == q.height } > 1 && q.formatId.isNotBlank()) {
                                        "quality_${q.height}_${q.formatId}"
                                    } else {
                                        "quality_${q.height}"
                                    }
                                    VeloChip(
                                        label = qualityLabel(q) + sizeHint,
                                        selected = isSelected,
                                        onClick = { viewModel.selectQuality(q) },
                                        numeric = true,
                                        modifier = Modifier.testTag(chipTag)
                                    )
                                }
                            }
                        }
                    }
                }

                if (isYtDlpFlow) {
                // Compact Advanced Options Sheet Trigger (Clip, Chapters, Conversion, Scheduling, Speed, Template)
                val activeDetails = listOfNotNull(
                    if (!state.audioOnly) state.videoContainer.label else "${state.audioBitrateKbps}k",
                    if (state.clipEnabled) str(R.string.clip_enable) else null,
                    state.selectedSubtitleLang?.uppercase(),
                    if (state.scheduledDelayMinutes > 0) "+${state.scheduledDelayMinutes}m" else null,
                    if (state.requireCharging) str(R.string.schedule_charging_badge) else null,
                    if (state.taskSpeedLimitKbps > 0) "${state.taskSpeedLimitKbps}K" else null
                )
                VeloBentoCard(
                    tone = VeloCardTone.Low,
                    contentPadding = PaddingValues(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                    onClick = { showAdvancedSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("capture_advanced_sheet_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = VeloIcons.Tune,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = str(R.string.capture_advanced_title),
                                    style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = activeDetails.joinToString(" • ").ifBlank {
                                        str(R.string.capture_advanced_sub)
                                    },
                                    style = VeloDS.type.caption,
                                    color = colors.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = VeloIcons.ExpandMore,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    }
                }
                }

                UniversalAdvancedOptionsCard(
                    state = state,
                    onUpdateAdvanced = { referer, headers, user, pass, mirrors, checksum, domain ->
                        viewModel.updateAdvancedOptions(
                            referer = referer,
                            customHeaders = headers,
                            basicAuthUser = user,
                            basicAuthPass = pass,
                            mirrors = mirrors,
                            expectedChecksum = checksum,
                            selectedAccountDomain = domain
                        )
                    },
                    onNavigateToAccounts = onNavigateToAccounts
                )

                Spacer(modifier = Modifier.height(4.dp))
            }

            // Sticky Thumb-Zone Action Bar
            val isPlaylist = info?.isPlaylist == true
            val playlistCount = state.selectedPlaylistIds.size
            val pageMedia = state.inspect as? InspectUi.PageMediaReady
            val pageSelectedCount = pageMedia?.selectedUrls?.size ?: 0
            val torrentReady = state.inspect as? InspectUi.TorrentReady
            val torrentSelectedCount = torrentReady?.selectedIndices?.size ?: 0
            val actionEnabled = state.urlInput.isNotBlank() &&
                (!isPlaylist || playlistCount > 0) &&
                (pageMedia == null || pageSelectedCount > 0) &&
                (torrentReady == null || torrentSelectedCount > 0)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(colors.hairline.copy(alpha = 0.6f))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    if (torrentReady != null) {
                        VeloButton(
                            text = str(R.string.torrent_download_selected, torrentSelectedCount),
                            leadingIcon = VeloIcons.Capture,
                            variant = VeloButtonVariant.Primary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = true) },
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("download_torrent_button")
                        )
                        VeloButton(
                            text = str(R.string.action_add_to_queue),
                            leadingIcon = VeloIcons.Add,
                            variant = VeloButtonVariant.Secondary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("queue_torrent_button")
                        )
                    } else if (pageMedia != null) {
                        VeloButton(
                            text = str(R.string.capture_page_download_selected, pageSelectedCount),
                            leadingIcon = VeloIcons.Capture,
                            variant = VeloButtonVariant.Primary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = true) },
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("download_scraped_button")
                        )
                        VeloButton(
                            text = str(R.string.action_add_to_queue),
                            leadingIcon = VeloIcons.Add,
                            variant = VeloButtonVariant.Secondary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("queue_scraped_button")
                        )
                    } else if (isPlaylist) {
                        VeloButton(
                            text = str(R.string.action_add_playlist_to_queue, playlistCount),
                            leadingIcon = VeloIcons.Playlist,
                            variant = VeloButtonVariant.Primary,
                            enabled = actionEnabled,
                            fillWidth = true,
                            onClick = { viewModel.submitDownload(prioritize = false) },
                            modifier = Modifier.testTag("queue_playlist_button")
                        )
                    } else if (state.batchUrls.size > 1) {
                        VeloButton(
                            text = str(R.string.capture_queue_all_btn, state.batchUrls.size),
                            leadingIcon = VeloIcons.Playlist,
                            variant = VeloButtonVariant.Primary,
                            fillWidth = true,
                            onClick = { viewModel.enqueueBatchLinks(prioritize = true) },
                            modifier = Modifier.testTag("download_batch_button")
                        )
                    } else {
                        VeloButton(
                            text = str(R.string.action_download_now),
                            leadingIcon = VeloIcons.Capture,
                            variant = VeloButtonVariant.Primary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = true) },
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("download_now_button")
                        )
                        VeloButton(
                            text = str(R.string.action_add_to_queue),
                            leadingIcon = VeloIcons.Add,
                            variant = VeloButtonVariant.Secondary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_to_queue_button")
                        )
                    }
                }
            }
        }
    }

    CaptureAdvancedSheet(
        visible = showAdvancedSheet,
        info = info,
        audioOnly = state.audioOnly,
        audioFormat = state.audioFormat,
        videoContainer = state.videoContainer,
        audioBitrateKbps = state.audioBitrateKbps,
        embedArtwork = state.embedArtwork,
        selectedSubtitleLang = state.selectedSubtitleLang,
        clipEnabled = state.clipEnabled,
        fromText = state.fromText,
        toText = state.toText,
        extraClips = state.extraClips,
        clipCheck = clipCheck,
        taskFilenameTemplate = state.taskFilenameTemplate,
        taskSpeedLimitKbps = state.taskSpeedLimitKbps,
        scheduledDelayMinutes = state.scheduledDelayMinutes,
        requireCharging = state.requireCharging,
        onSelectSubtitle = viewModel::setSelectedSubtitle,
        onSetClipEnabled = viewModel::setClipEnabled,
        onClipRangeChange = viewModel::onClipRangeSliderChange,
        onFromChange = viewModel::onFromTextChanged,
        onToChange = viewModel::onToTextChanged,
        onSetVideoContainer = viewModel::setVideoContainer,
        onSetAudioBitrate = viewModel::setAudioBitrateKbps,
        onSetEmbedArtwork = viewModel::setEmbedArtwork,
        onAddExtraClip = { viewModel.addCurrentRangeAsExtraClip(durationSec) },
        onRemoveExtraClip = viewModel::removeExtraClip,
        onSelectChapter = viewModel::selectChapterForClip,
        onFilenameTemplateChange = viewModel::onTaskFilenameTemplateChange,
        onSetSpeedLimit = viewModel::setTaskSpeedLimitKbps,
        onSetScheduledDelay = viewModel::setScheduledDelayMinutes,
        onSetRequireCharging = viewModel::setRequireCharging,
        onDismiss = { showAdvancedSheet = false }
    )

    SubscribeFeedDialog(
        visible = showSubscribeDialog,
        feedTitle = info?.title ?: "",
        defaultAudioOnly = state.audioOnly,
        onConfirm = viewModel::subscribeToCurrentFeed,
        onDismiss = { showSubscribeDialog = false }
    )

    SupportedPlatformsSheet(
        visible = showPlatformsSheet,
        onDismiss = { showPlatformsSheet = false }
    )

    val confirm = state.pendingConfirm
    val confirmSizeText = if (confirm != null && confirm.estimatedBytes > 0) {
        "≈ ${formatBytes(confirm.estimatedBytes)}"
    } else {
        str(R.string.confirm_download_unknown_size)
    }

    VeloDialog(
        visible = confirm != null,
        onDismiss = viewModel::dismissPendingDownload,
        title = str(R.string.confirm_download_title),
        confirmLabel = str(R.string.action_start),
        onConfirm = viewModel::confirmPendingDownload,
        dismissLabel = str(R.string.action_cancel)
    ) {
        if (confirm != null) {
            Text(
                text = str(R.string.confirm_download_type, confirm.summaryType),
                style = VeloDS.type.body,
                color = colors.textPrimary
            )
            Text(
                text = str(R.string.confirm_download_size, confirmSizeText),
                style = VeloDS.type.monoTabular,
                color = colors.accent
            )
            if (confirm.clipStart >= 0 && confirm.clipEnd > confirm.clipStart) {
                Text(
                    text = str(
                        R.string.confirm_download_clip,
                        formatTime(confirm.clipStart),
                        formatTime(confirm.clipEnd)
                    ),
                    style = VeloDS.type.monoTabular,
                    color = colors.textSecondary
                )
            }
            if (confirm.estimatedBytes > 0) {
                Text(
                    text = str(R.string.confirm_download_note),
                    style = VeloDS.type.caption,
                    color = colors.textSecondary
                )
            }
        }
    }

    UniversalCaptureDialogs(
        state = state,
        onConfirmHttp = viewModel::confirmHttpWarning,
        onDismissHttp = viewModel::dismissHttpWarning,
        onConfirmApk = viewModel::confirmApkWarning,
        onDismissApk = viewModel::dismissApkWarning,
        onConfirmDuplicate = viewModel::confirmDuplicateDownload,
        onDismissDuplicate = viewModel::dismissDuplicateDownload,
        onDismissAuthPrompt = viewModel::dismissAuthPrompt,
        onNavigateToAccounts = onNavigateToAccounts,
        onOpenSniffer = { url ->
            viewModel.dismissSnifferPrompt()
            onOpenBrowser(com.mediaarchiver.engine.cleanUrl(url) ?: "https://google.com")
        },
        onDismissSnifferPrompt = viewModel::dismissSnifferPrompt,
        onForceDirect = viewModel::forceDirectDownload
    )
}
