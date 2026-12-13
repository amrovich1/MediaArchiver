package com.mediaarchiver.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mediaarchiver.R
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.engine.MediaInfo
import com.mediaarchiver.engine.SUPPORTED_PLATFORMS
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.engine.qualityLabel
import com.mediaarchiver.ui.components.VeloBrandHeader
import com.mediaarchiver.ui.components.VeloNeonProgressBar
import com.mediaarchiver.ui.theme.VeloNumericStyle
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.CaptureUiState
import com.mediaarchiver.ui.viewmodel.CaptureViewModel
import com.mediaarchiver.ui.viewmodel.ClipError
import com.mediaarchiver.ui.viewmodel.InspectUi
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaptureScreen(
    state: CaptureUiState,
    viewModel: CaptureViewModel,
    isActiveDownloading: Boolean,
    activeCount: Int,
    onToggleLanguageQuick: () -> Unit,
    onDownloadStarted: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(Unit) {
        val text = clipboard.getText()?.text
        viewModel.checkClipboardCandidate(text)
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            VeloBrandHeader(
                isActiveDownloading = isActiveDownloading,
                activeCount = activeCount,
                modifier = Modifier.fillMaxWidth(),
                trailingContent = {
                    FilledTonalButton(
                        onClick = onToggleLanguageQuick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("quick_lang_toggle")
                    ) {
                        Text(
                            text = "AR / EN",
                            style = VeloNumericStyle.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            )

            // Smart Clipboard Detection Banner
            AnimatedVisibility(visible = state.clipboardCandidate != null) {
                state.clipboardCandidate?.let { candidate ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                RoundedCornerShape(16.dp)
                            )
                            .testTag("clipboard_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = str(R.string.clipboard_detected_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = candidate,
                                    style = VeloNumericStyle.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { viewModel.acceptClipboardCandidate() },
                                modifier = Modifier.testTag("clipboard_use_button")
                            ) {
                                Text(str(R.string.clipboard_use_link))
                            }
                            IconButton(
                                onClick = { viewModel.dismissClipboardCandidate() },
                                modifier = Modifier.testTag("clipboard_dismiss_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = str(R.string.clipboard_dismiss),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // URL Input Card with gentle calm-neon border
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.32f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)
                            )
                        ),
                        RoundedCornerShape(20.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = state.urlInput,
                        onValueChange = viewModel::onUrlChanged,
                        label = { Text(str(R.string.capture_url_label)) },
                        placeholder = { Text(str(R.string.capture_url_placeholder)) },
                        singleLine = true,
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (state.urlInput.isNotEmpty()) {
                                    IconButton(
                                        onClick = viewModel::clearUrl,
                                        modifier = Modifier.testTag("clear_url_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Clear,
                                            contentDescription = str(R.string.action_clear)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val pasted = clipboard.getText()?.text
                                        if (!pasted.isNullOrBlank()) {
                                            viewModel.onUrlChanged(pasted)
                                        }
                                    },
                                    modifier = Modifier.testTag("paste_url_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentPaste,
                                        contentDescription = str(R.string.action_paste),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("url_input_field")
                    )

                    // Mode Toggle (Video / Audio)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = !state.audioOnly,
                            onClick = { viewModel.setAudioOnly(false) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = { Text(str(R.string.mode_video)) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("mode_video_chip")
                        )
                        FilterChip(
                            selected = state.audioOnly,
                            onClick = { viewModel.setAudioOnly(true) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AudioFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = { Text(str(R.string.mode_audio)) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("mode_audio_chip")
                        )
                    }
                }
            }

            // Inspection State: Supported Platforms Strip / Shimmer Loading / Preview Card / Fallback Message
            when (val inspect = state.inspect) {
                is InspectUi.Idle -> {
                    if (state.urlInput.isBlank()) {
                        SupportedPlatformsCard()
                    }
                }
                is InspectUi.Loading -> {
                    InspectShimmerCard()
                }
                is InspectUi.Failed -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = str(R.string.inspect_failed_fallback, state.selectedHeight),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            if (inspect.reason.isNotBlank()) {
                                Text(
                                    text = inspect.reason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                is InspectUi.Ready -> {
                    MediaPreviewCard(info = inspect.info)

                    if (inspect.info.isPlaylist) {
                        PlaylistSelectionCard(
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
                            onSelectAll = viewModel::selectAllPlaylist
                        )
                    }
                }
            }

            // Options Card (Quality / Audio Format / Subtitles)
            if (state.audioOnly) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = str(R.string.audio_format_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AudioFormat.entries.forEach { fmt ->
                                val sizeHint = if (info != null && info.audioBytes > 0 && fmt == AudioFormat.M4A) {
                                    " • ${formatBytes(info.audioBytes)}"
                                } else ""
                                FilterChip(
                                    selected = state.audioFormat == fmt,
                                    onClick = { viewModel.setAudioFormat(fmt) },
                                    label = {
                                        Text(
                                            text = fmt.label + sizeHint,
                                            style = VeloNumericStyle
                                        )
                                    },
                                    modifier = Modifier.testTag("audio_fmt_${fmt.ext}")
                                )
                            }
                        }
                    }
                }
            } else if (info != null && !(info.isPlaylist && state.playlistPerVideoMode && info.subtitles.isEmpty())) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!(info.isPlaylist && state.playlistPerVideoMode)) {
                            Text(
                                text = if (info.isPlaylist) str(R.string.playlist_global_quality_title)
                                else str(R.string.quality_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            val displayQualities = if (info.qualities.isNotEmpty()) {
                                info.qualities
                            } else if (info.isPlaylist) {
                                listOf(2160, 1440, 1080, 720, 480, 360).map {
                                    com.mediaarchiver.engine.QualityOption(height = it)
                                }
                            } else {
                                emptyList()
                            }
                            if (displayQualities.isEmpty()) {
                                Text(
                                    text = str(R.string.no_video_qualities),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    displayQualities.forEach { q ->
                                        val sizeHint = if (q.bytes > 0) " • ${formatBytes(q.bytes)}" else ""
                                        FilterChip(
                                            selected = state.selectedHeight == q.height,
                                            onClick = { viewModel.setSelectedHeight(q.height) },
                                            label = {
                                                Text(
                                                    text = qualityLabel(q) + sizeHint,
                                                    style = VeloNumericStyle
                                                )
                                            },
                                            modifier = Modifier.testTag("quality_${q.height}")
                                        )
                                    }
                                }
                            }
                        }

                        if (info.subtitles.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Subtitles,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = str(R.string.subtitles_title),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = state.selectedSubtitleLang == null,
                                    onClick = { viewModel.setSelectedSubtitle(null) },
                                    label = { Text(str(R.string.subtitles_none)) }
                                )
                                info.subtitles.forEach { sub ->
                                    FilterChip(
                                        selected = state.selectedSubtitleLang == sub.langCode,
                                        onClick = { viewModel.setSelectedSubtitle(sub.langCode) },
                                        label = { Text(sub.label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Visual Clip Trimmer (hidden for playlists)
            if (info == null || !info.isPlaylist) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCut,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = str(R.string.clip_enable),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Switch(
                                checked = state.clipEnabled,
                                onCheckedChange = viewModel::setClipEnabled,
                                modifier = Modifier.testTag("clip_toggle")
                            )
                        }

                        AnimatedVisibility(visible = state.clipEnabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (durationSec > 1) {
                                    val startVal = (clipCheck?.startSec ?: 0)
                                        .coerceIn(0, durationSec - 1).toFloat()
                                    val endVal = (clipCheck?.endSec ?: durationSec)
                                        .coerceIn(startVal.roundToInt() + 1, durationSec).toFloat()
                                    RangeSlider(
                                        value = startVal..endVal,
                                        onValueChange = { range ->
                                            val s = range.start.roundToInt()
                                            val e = range.endInclusive.roundToInt().coerceAtLeast(s + 1)
                                            viewModel.onClipRangeSliderChange(s, e)
                                        },
                                        valueRange = 0f..durationSec.toFloat(),
                                        modifier = Modifier.testTag("clip_range_slider")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = state.fromText,
                                        onValueChange = viewModel::onFromTextChanged,
                                        label = { Text(str(R.string.clip_from)) },
                                        placeholder = { Text("0:00") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("clip_from_input")
                                    )
                                    OutlinedTextField(
                                        value = state.toText,
                                        onValueChange = viewModel::onToTextChanged,
                                        label = { Text(str(R.string.clip_to)) },
                                        placeholder = { Text("1:30") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("clip_to_input")
                                    )
                                }

                                if (durationSec > 0) {
                                    val clipLen = if (clipCheck != null && clipCheck.errorType == null) {
                                        clipCheck.endSec - clipCheck.startSec
                                    } else 0
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = str(R.string.clip_duration, formatTime(durationSec)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (clipLen > 0) {
                                            Text(
                                                text = str(R.string.clip_selected_range, formatTime(clipLen)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }

                                val clipErrText = when (clipCheck?.errorType) {
                                    ClipError.FORMAT -> str(R.string.clip_error_format)
                                    ClipError.NEED_END -> str(R.string.clip_error_need_end)
                                    ClipError.ORDER -> str(R.string.clip_error_order)
                                    ClipError.START_BOUNDS -> str(R.string.clip_error_start_bounds, formatTime(durationSec))
                                    ClipError.END_BOUNDS -> str(R.string.clip_error_end_bounds, formatTime(durationSec))
                                    null -> null
                                }
                                if (clipErrText != null && (state.fromText.isNotBlank() || state.toText.isNotBlank())) {
                                    Text(
                                        text = clipErrText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Action Buttons (Download Now + Add to Queue)
            val isPlaylist = info?.isPlaylist == true
            val playlistCount = state.selectedPlaylistIds.size
            val enabled = state.urlInput.isNotBlank() && (!isPlaylist || playlistCount > 0)

            if (isPlaylist) {
                Button(
                    onClick = {
                        viewModel.submitDownload(prioritize = false) { count ->
                            if (count > 0) onDownloadStarted(true)
                        }
                    },
                    enabled = enabled,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("queue_playlist_button")
                ) {
                    Icon(imageVector = Icons.Rounded.PlaylistPlay, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = str(R.string.action_add_playlist_to_queue, playlistCount),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            viewModel.submitDownload(prioritize = true) {
                                onDownloadStarted(true)
                            }
                        },
                        enabled = enabled,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(54.dp)
                            .testTag("download_now_button")
                    ) {
                        Icon(imageVector = Icons.Rounded.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = str(R.string.action_download_now),
                            maxLines = 1,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.submitDownload(prioritize = false) {
                                onDownloadStarted(false)
                            }
                        },
                        enabled = enabled,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("add_to_queue_button")
                    ) {
                        Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = str(R.string.action_add_to_queue),
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Status / Feedback banner
            val feedbackText = when {
                state.feedbackKey == "invalid_url" -> str(R.string.status_invalid_url)
                state.feedbackKey == "check_clip" -> str(R.string.status_check_clip)
                state.feedbackKey == "shared" -> str(R.string.status_shared_received)
                state.feedbackKey == "queued_one" -> str(R.string.status_added_to_queue)
                state.feedbackKey?.startsWith("queued_batch:") == true -> {
                    val c = state.feedbackKey.substringAfter(":").toIntOrNull() ?: 0
                    str(R.string.status_playlist_queued, c)
                }
                else -> null
            }
            if (feedbackText != null) {
                Text(
                    text = feedbackText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.feedbackKey == "invalid_url" || state.feedbackKey == "check_clip") {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Optional Size Confirmation Dialog (when enabled in Settings)
    val confirm = state.pendingConfirm
    if (confirm != null) {
        val sizeText = if (confirm.estimatedBytes > 0) {
            "≈ ${formatBytes(confirm.estimatedBytes)}"
        } else {
            str(R.string.confirm_download_unknown_size)
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissPendingDownload,
            title = { Text(str(R.string.confirm_download_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(str(R.string.confirm_download_type, confirm.summaryType))
                    Text(str(R.string.confirm_download_size, sizeText))
                    if (confirm.clipStart >= 0 && confirm.clipEnd > confirm.clipStart) {
                        Text(
                            str(
                                R.string.confirm_download_clip,
                                formatTime(confirm.clipStart),
                                formatTime(confirm.clipEnd)
                            )
                        )
                    }
                    if (confirm.estimatedBytes > 0) {
                        Text(
                            text = str(R.string.confirm_download_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.confirmPendingDownload { onDownloadStarted(confirm.prioritize) }
                    },
                    modifier = Modifier.testTag("confirm_dialog_yes")
                ) {
                    Text(str(R.string.action_start))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = viewModel::dismissPendingDownload) {
                    Text(str(R.string.action_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupportedPlatformsCard() {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                RoundedCornerShape(18.dp)
            )
            .testTag("supported_platforms_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = str(R.string.supported_platforms_title),
                    style = MaterialTheme.typography.titleSmall
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SUPPORTED_PLATFORMS.forEach { platform ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.border(
                            0.75.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                            RoundedCornerShape(10.dp)
                        )
                    ) {
                        Text(
                            text = platform,
                            style = VeloNumericStyle.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = str(R.string.supported_platforms_more),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InspectShimmerCard() {
    val infinite = rememberInfiniteTransition(label = "shimmer")
    val alpha by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse),
        label = "shimmer_alpha"
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                RoundedCornerShape(18.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 110.dp, height = 64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha))
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha))
                    )
                    Text(
                        text = str(R.string.inspect_loading),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            VeloNeonProgressBar(progress = null)
        }
    }
}

@Composable
private fun MediaPreviewCard(info: MediaInfo) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.30f)
                    )
                ),
                RoundedCornerShape(20.dp)
            )
            .testTag("media_preview_card")
    ) {
        Column {
            if (info.thumbnailUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                ) {
                    AsyncImage(
                        model = info.thumbnailUrl,
                        contentDescription = info.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                                )
                            )
                    )
                    if (info.platform.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = info.platform,
                                style = VeloNumericStyle.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (info.durationSec > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.72f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = formatTime(info.durationSec),
                                style = VeloNumericStyle.copy(color = Color.White),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (info.thumbnailUrl.isBlank() && info.platform.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = info.platform,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = info.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (info.uploader.isNotBlank()) {
                    Text(
                        text = info.uploader,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaylistSelectionCard(
    info: MediaInfo,
    selectedIds: Set<String>,
    perVideoMode: Boolean,
    itemQualities: Map<String, Int>,
    globalHeight: Int,
    globalAudioOnly: Boolean,
    audioFormatLabel: String,
    onSetPerVideoMode: (Boolean) -> Unit,
    onSetItemQuality: (String, Int) -> Unit,
    onToggle: (String) -> Unit,
    onSelectAll: (Boolean) -> Unit
) {
    val qualityPresets = remember(info.qualities) {
        val fromInspect = info.qualities.map { it.height }.filter { it > 0 }
        val defaults = listOf(2160, 1440, 1080, 720, 480, 360)
        (fromInspect + defaults).distinct().sortedDescending()
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                RoundedCornerShape(18.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = str(R.string.playlist_title, info.playlistEntries.size),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onSelectAll(true) }) {
                        Text(str(R.string.playlist_select_all))
                    }
                    TextButton(onClick = { onSelectAll(false) }) {
                        Text(str(R.string.playlist_clear_all))
                    }
                }
            }

            // Global Quality vs Per-Video Quality toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !perVideoMode,
                    onClick = { onSetPerVideoMode(false) },
                    label = { Text(str(R.string.playlist_mode_global)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("playlist_global_quality_chip")
                )
                FilterChip(
                    selected = perVideoMode,
                    onClick = { onSetPerVideoMode(true) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(str(R.string.playlist_mode_per_video)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("playlist_per_video_quality_chip")
                )
            }

            if (perVideoMode) {
                Text(
                    text = str(R.string.playlist_per_video_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(info.playlistEntries, key = { it.id }) { entry ->
                    val checked = entry.id in selectedIds
                    val itemChoice = itemQualities[entry.id] ?: if (globalAudioOnly) 0 else globalHeight
                    val itemLabel = if (itemChoice <= 0) {
                        "${str(R.string.mode_audio)} ($audioFormatLabel)"
                    } else {
                        "${itemChoice}p"
                    }
                    var menuExpanded by remember(entry.id) { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggle(entry.id) }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggle(entry.id) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (entry.durationSec > 0) {
                                Text(
                                    text = formatTime(entry.durationSec),
                                    style = VeloNumericStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                                )
                            }
                        }

                        if (perVideoMode) {
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            0.75.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { menuExpanded = true }
                                        .testTag("playlist_item_quality_${entry.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = itemLabel,
                                            style = VeloNumericStyle.copy(
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDropDown,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    qualityPresets.forEach { h ->
                                        DropdownMenuItem(
                                            text = { Text(qualityLabel(h), style = VeloNumericStyle) },
                                            onClick = {
                                                onSetItemQuality(entry.id, h)
                                                menuExpanded = false
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("${str(R.string.mode_audio)} ($audioFormatLabel)") },
                                        onClick = {
                                            onSetItemQuality(entry.id, 0)
                                            menuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
