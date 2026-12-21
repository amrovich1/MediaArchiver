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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.mediaarchiver.ui.designsystem.VeloCollapsibleCard
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mediaarchiver.R
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.data.prefs.DownloadPresetProfile
import com.mediaarchiver.data.prefs.RecentCaptureLink
import com.mediaarchiver.domain.ClipError
import com.mediaarchiver.domain.ClipValidation
import com.mediaarchiver.engine.ChapterOption
import com.mediaarchiver.engine.DirectFileInfo
import com.mediaarchiver.engine.EarlyInspectMeta
import com.mediaarchiver.engine.MediaInfo
import com.mediaarchiver.engine.SUPPORTED_PLATFORMS
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.engine.qualityLabel
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSegmentItem
import com.mediaarchiver.ui.designsystem.VeloSegmentedControl
import com.mediaarchiver.ui.designsystem.VeloSkeleton
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.designsystem.VeloToggle
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.InspectUi
import kotlin.math.roundToInt

@Composable
internal fun ClipboardSuggestionBanner(
    candidate: String,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    VeloBentoCard(
        tone = VeloCardTone.Elevated,
        neonColor = colors.accent,
        contentPadding = PaddingValues(horizontal = VeloSpacing.sm, vertical = VeloSpacing.xs),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("clipboard_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(VeloRadii.sm))
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = VeloIcons.Link,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = str(R.string.clipboard_detected_title),
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
                Text(
                    text = candidate,
                    style = VeloDS.type.monoTabular,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            com.mediaarchiver.ui.designsystem.VeloButton(
                text = str(R.string.clipboard_use_link),
                compact = true,
                onClick = onAccept,
                modifier = Modifier.testTag("clipboard_use_button")
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .testTag("clipboard_dismiss_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = VeloIcons.Close,
                    contentDescription = str(R.string.clipboard_dismiss),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun CaptureRecentsCard(
    recentLinks: List<RecentCaptureLink>,
    onSelectRecent: (String) -> Unit,
    onClearRecents: () -> Unit,
    onOpenPlatforms: () -> Unit
) {
    val colors = VeloDS.colors
    Column(verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)) {
        if (recentLinks.isNotEmpty()) {
            VeloCollapsibleCard(
                title = str(R.string.capture_recents_title),
                subtitle = "${recentLinks.size}",
                leadingIcon = VeloIcons.History,
                defaultExpanded = false,
                headerTag = "capture_recents_card",
                trailingHeaderContent = {
                    Text(
                        text = str(R.string.action_clear),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(VeloRadii.sm))
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null,
                                onClick = onClearRecents
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)) {
                    recentLinks.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(VeloRadii.md))
                                .background(colors.surfaceLow)
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null
                                ) { onSelectRecent(item.url) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 48.dp, height = 36.dp)
                                    .clip(RoundedCornerShape(VeloRadii.sm))
                                    .background(colors.surfaceHigh),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = item.thumbnailUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = VeloIcons.Link,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                                    color = colors.textPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = listOfNotNull(
                                    item.platform.takeIf { it.isNotBlank() },
                                    if (item.durationSec > 0) formatTime(item.durationSec) else null
                                ).joinToString(" • ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = VeloDS.type.monoTabular,
                                        color = colors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                            Icon(
                                imageVector = VeloIcons.Capture,
                                contentDescription = str(R.string.clipboard_use_link),
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Compact supported platforms chip trigger with neon border
        VeloBentoCard(
            tone = VeloCardTone.Low,
            contentPadding = PaddingValues(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
            onClick = onOpenPlatforms,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("supported_platforms_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = VeloIcons.Public,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = str(R.string.supported_platforms_title),
                            style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (com.mediaarchiver.BuildConfig.IS_PLAY_EDITION) {
                                "Archive.org, Drive, Dropbox, FTP ${str(R.string.supported_platforms_more)}"
                            } else {
                                "YouTube, Instagram, Telegram, TikTok ${str(R.string.supported_platforms_more)}"
                            },
                            style = VeloDS.type.caption,
                            color = colors.textSecondary,
                            maxLines = 3,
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SupportedPlatformsSheet(
    visible: Boolean,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text(
            text = str(R.string.supported_platforms_title),
            style = VeloDS.type.headline,
            color = colors.textPrimary
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Text(
                text = str(R.string.capture_platforms_subtitle),
                style = VeloDS.type.body,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                SUPPORTED_PLATFORMS.forEach { platform ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(VeloRadii.pill))
                            .background(colors.surfaceHigh)
                            .border(0.75.dp, colors.hairline, RoundedCornerShape(VeloRadii.pill))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = platform,
                            style = VeloDS.type.monoTabular,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier.fillMaxWidth().background(colors.surface).padding(top = 8.dp)
        ) {
        VeloButton(
            text = str(R.string.action_done),
            onClick = onDismiss,
            variant = VeloButtonVariant.Secondary,
            fillWidth = true
        )
        }
    }
}

@Composable
internal fun HomeStatsSummaryStrip(
    activeCount: Int,
    libraryCount: Int,
    totalBytes: Long,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    VeloBentoCard(
        tone = VeloCardTone.Low,
        contentPadding = PaddingValues(horizontal = VeloSpacing.md, vertical = VeloSpacing.xs),
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_stats_summary_strip")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = VeloIcons.Queue,
                    contentDescription = null,
                    tint = if (activeCount > 0) colors.accent else colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = str(R.string.home_stats_active, activeCount),
                    style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
                    color = if (activeCount > 0) colors.accent else colors.textSecondary
                )
            }
            Text(
                text = str(R.string.home_stats_saved, libraryCount, formatBytes(totalBytes)),
                style = VeloDS.type.monoTabular,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
internal fun ProfileQuickSelectorRow(
    profiles: List<DownloadPresetProfile>,
    selectedProfileId: String,
    isArabic: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (profiles.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        profiles.forEach { profile ->
            val label = if (isArabic) profile.titleAr else profile.titleEn
            VeloChip(
                label = label,
                selected = profile.id == selectedProfileId,
                onClick = { onSelect(profile.id) },
                modifier = Modifier.testTag("capture_profile_chip_${profile.id}")
            )
        }
    }
}

@Composable
internal fun BatchLinksBanner(
    count: Int,
    onQueueAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    VeloBentoCard(
        tone = VeloCardTone.Elevated,
        neonColor = colors.accent,
        contentPadding = PaddingValues(VeloSpacing.md),
        modifier = modifier
            .fillMaxWidth()
            .testTag("capture_batch_links_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = str(R.string.share_batch_detected_fmt, count),
                    style = VeloDS.type.title,
                    color = colors.accent
                )
                Text(
                    text = str(R.string.capture_batch_sub),
                    style = VeloDS.type.caption,
                    color = colors.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(VeloSpacing.xs))
            VeloButton(
                text = str(R.string.capture_queue_all_btn, count),
                leadingIcon = VeloIcons.Playlist,
                variant = VeloButtonVariant.Primary,
                onClick = onQueueAll,
                modifier = Modifier.testTag("capture_queue_all_button")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InlineFilenameTemplateStrip(
    templateValue: String,
    onTemplateChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val tokens = listOf("{title}", "{date}", "{channel}", "{quality}", "{seq}")
    VeloBentoCard(
        tone = VeloCardTone.Low,
        contentPadding = PaddingValues(VeloSpacing.sm),
        modifier = modifier
            .fillMaxWidth()
            .testTag("capture_inline_filename_card")
    ) {
        VeloTextField(
            value = templateValue,
            onValueChange = onTemplateChange,
            label = str(R.string.capture_inline_filename_label),
            placeholder = "{title}",
            leadingIcon = VeloIcons.Rename,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("capture_inline_filename_input")
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tokens.forEach { tok ->
                VeloChip(
                    label = tok,
                    selected = templateValue.contains(tok),
                    onClick = {
                        val next = if (templateValue.isBlank()) tok else "${templateValue.trim()}_$tok"
                        onTemplateChange(next)
                    },
                    modifier = Modifier.testTag("filename_token_$tok")
                )
            }
        }
    }
}

@Composable
internal fun CaptureSkeletonCard(earlyMeta: EarlyInspectMeta? = null) {
    val colors = VeloDS.colors
    VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
        if (earlyMeta != null && (earlyMeta.title.isNotBlank() || earlyMeta.thumbnailUrl.isNotBlank())) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (earlyMeta.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = earlyMeta.thumbnailUrl,
                        contentDescription = earlyMeta.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 88.dp, height = 60.dp)
                            .clip(RoundedCornerShape(VeloRadii.sm))
                    )
                } else {
                    VeloSkeleton(
                        modifier = Modifier.size(width = 88.dp, height = 60.dp),
                        height = 60.dp,
                        cornerRadius = VeloRadii.sm
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    if (earlyMeta.platform.isNotBlank()) {
                        Text(
                            text = earlyMeta.platform,
                            style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                            color = colors.accent
                        )
                    }
                    Text(
                        text = earlyMeta.title.ifBlank { str(R.string.inspect_loading) },
                        style = VeloDS.type.title,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(VeloSpacing.sm))
        } else {
            VeloSkeleton(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                height = 160.dp,
                cornerRadius = VeloRadii.md
            )
            Spacer(modifier = Modifier.height(VeloSpacing.sm))
            VeloSkeleton(modifier = Modifier.fillMaxWidth(0.85f), height = 18.dp)
            Spacer(modifier = Modifier.height(VeloSpacing.xs))
            VeloSkeleton(modifier = Modifier.fillMaxWidth(0.5f), height = 14.dp)
            Spacer(modifier = Modifier.height(VeloSpacing.sm))
        }
        Text(
            text = str(R.string.inspect_loading),
            style = VeloDS.type.caption,
            color = colors.accent
        )
        Spacer(modifier = Modifier.height(6.dp))
        VeloLinearProgress(progress = null, height = 3.dp)
    }
}

@Composable
internal fun MediaPreviewBentoCard(info: MediaInfo) {
    val colors = VeloDS.colors
    VeloBentoCard(
        tone = VeloCardTone.Default,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("media_preview_card")
    ) {
        if (info.thumbnailUrl.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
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
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(VeloRadii.pill))
                            .background(colors.surface.copy(alpha = 0.9f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = info.platform,
                            style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                            color = colors.accent
                        )
                    }
                }
                if (info.durationSec > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(VeloRadii.sm))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = formatTime(info.durationSec),
                            style = VeloDS.type.monoTabular,
                            color = Color.White
                        )
                    }
                }
            }
        }
        Column(
            modifier = Modifier.padding(VeloSpacing.md),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (info.thumbnailUrl.isBlank() && info.platform.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.accentSoft)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = info.platform,
                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                        color = colors.accent
                    )
                }
            }
            Text(
                text = info.title,
                style = VeloDS.type.title,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (info.uploader.isNotBlank()) {
                Text(
                    text = info.uploader,
                    style = VeloDS.type.caption,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun PlaylistSelectionBentoCard(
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
    onSelectAll: (Boolean) -> Unit,
    onSubscribe: () -> Unit
) {
    val colors = VeloDS.colors
    val qualityPresets = remember(info.qualities) {
        val fromInspect = info.qualities.map { it.height }.filter { it > 0 }
        val defaults = listOf(2160, 1440, 1080, 720, 480, 360)
        (fromInspect + defaults).distinct().sortedDescending()
    }

    VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = str(R.string.playlist_title, info.playlistEntries.size),
                style = VeloDS.type.title,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                VeloChip(
                    label = str(R.string.sub_subscribe_btn),
                    selected = false,
                    leadingIcon = VeloIcons.Subscriptions,
                    onClick = onSubscribe,
                    modifier = Modifier.testTag("playlist_subscribe_button")
                )
                Text(
                    text = str(R.string.playlist_select_all),
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { onSelectAll(true) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
                Text(
                    text = str(R.string.playlist_clear_all),
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textSecondary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { onSelectAll(false) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(VeloSpacing.xs))

        VeloSegmentedControl(
            items = listOf(
                VeloSegmentItem(false, str(R.string.playlist_mode_global), "playlist_global_quality_chip"),
                VeloSegmentItem(true, str(R.string.playlist_mode_per_video), "playlist_per_video_quality_chip")
            ),
            selected = perVideoMode,
            onSelect = onSetPerVideoMode
        )

        if (perVideoMode) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = str(R.string.playlist_per_video_hint),
                style = VeloDS.type.caption,
                color = colors.accent
            )
        }

        Spacer(modifier = Modifier.height(VeloSpacing.xs))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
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
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { onToggle(entry.id) }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { onToggle(entry.id) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = colors.accent,
                            checkmarkColor = colors.onAccent
                        )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.title,
                            style = VeloDS.type.body,
                            color = colors.textPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (entry.durationSec > 0) {
                            Text(
                                text = formatTime(entry.durationSec),
                                style = VeloDS.type.monoTabular,
                                color = colors.textSecondary
                            )
                        }
                    }

                    if (perVideoMode) {
                        Box {
                            Surface(
                                shape = RoundedCornerShape(VeloRadii.sm),
                                color = colors.accentSoft,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(VeloRadii.sm))
                                    .minimumInteractiveComponentSize()
                                    .clickable(
                                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null
                                    ) { menuExpanded = true }
                                    .testTag("playlist_item_quality_${entry.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = itemLabel,
                                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.accent
                                    )
                                    Icon(
                                        imageVector = VeloIcons.ArrowDropDown,
                                        contentDescription = null,
                                        tint = colors.accent,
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
                                        text = { Text(qualityLabel(h), style = VeloDS.type.monoTabular) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DirectFilePreviewBentoCard(
    file: DirectFileInfo,
    selectedCategory: com.mediaarchiver.data.prefs.DownloadFileCategory = file.detectedCategory
) {
    val colors = VeloDS.colors
    val isImage = file.mimeType.startsWith("image/", ignoreCase = true)
    val isAudio = file.mimeType.startsWith("audio/", ignoreCase = true)
    val isVideo = file.mimeType.startsWith("video/", ignoreCase = true)
    val extLabel = file.fileName.substringAfterLast('.', "").uppercase().ifBlank { "FILE" }
    val sizeText = if (file.contentLength > 0L) formatBytes(file.contentLength)
    else str(R.string.capture_direct_unknown_size)
    val categoryLabel = categoryDisplayLabel(selectedCategory)
    val mimeLabel = file.mimeType.ifBlank { "application/octet-stream" }

    VeloBentoCard(
        tone = VeloCardTone.Default,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("direct_file_preview_card")
    ) {
        if (isImage) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(colors.surfaceHigh)
            ) {
                AsyncImage(
                    model = file.finalUrl.ifBlank { file.url },
                    contentDescription = file.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.surface.copy(alpha = 0.9f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$categoryLabel • $extLabel",
                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                        color = colors.accent
                    )
                }
            }
        }
        Column(
            modifier = Modifier.padding(VeloSpacing.md),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isImage) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(VeloRadii.md))
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isVideo -> VeloIcons.Video
                                isAudio -> VeloIcons.Audio
                                else -> VeloIcons.Storage
                            },
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$categoryLabel • ${str(R.string.capture_direct_title)}",
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.accent
                    )
                    Text(
                        text = file.fileName,
                        style = VeloDS.type.title,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.surfaceHigh)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$extLabel • $sizeText",
                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.surfaceHigh)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = mimeLabel,
                        style = VeloDS.type.monoTabular,
                        color = colors.textSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.accentSoft)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (file.supportsRange) str(R.string.capture_direct_resumable)
                        else str(R.string.capture_direct_single),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.accent
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.surfaceHigh)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Downloads/Velo/${selectedCategory.defaultSubfolder}",
                        style = VeloDS.type.monoTabular,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
internal fun PageMediaPickerBentoCard(
    state: InspectUi.PageMediaReady,
    onToggleItem: (String) -> Unit,
    onToggleShowSmallIcons: () -> Unit,
    onSelectAll: (Boolean) -> Unit
) {
    val colors = VeloDS.colors
    val smallIconsCount = state.page.items.count { it.isSmallIcon }
    val visibleItems = remember(state.page.items, state.showSmallIcons) {
        if (state.showSmallIcons) state.page.items
        else state.page.items.filterNot { it.isSmallIcon }.ifEmpty { state.page.items }
    }

    VeloBentoCard(
        tone = VeloCardTone.Default,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("page_media_picker_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = str(R.string.capture_page_title, visibleItems.size),
                    style = VeloDS.type.title,
                    color = colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.page.pageTitle.isNotBlank()) {
                    Text(
                        text = state.page.pageTitle,
                        style = VeloDS.type.caption,
                        color = colors.textSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = str(R.string.playlist_select_all),
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { onSelectAll(true) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
                Text(
                    text = str(R.string.playlist_clear_all),
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textSecondary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { onSelectAll(false) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        if (smallIconsCount > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            VeloChip(
                label = if (state.showSmallIcons) str(R.string.capture_page_hide_icons)
                else str(R.string.capture_page_show_icons_fmt, smallIconsCount),
                selected = state.showSmallIcons,
                onClick = onToggleShowSmallIcons,
                modifier = Modifier.testTag("toggle_small_icons_chip")
            )
        }

        Spacer(modifier = Modifier.height(VeloSpacing.xs))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(visibleItems, key = { it.url }) { item ->
                val checked = item.url in state.selectedUrls
                val extLabel = item.fileName.substringAfterLast('.', "").uppercase().ifBlank { "FILE" }
                val sizeStr = if (item.sizeBytes > 0L) formatBytes(item.sizeBytes)
                else str(R.string.capture_direct_unknown_size)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(VeloRadii.md))
                        .background(if (checked) colors.accentSoft.copy(alpha = 0.45f) else colors.surfaceLow)
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { onToggleItem(item.url) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { onToggleItem(item.url) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = colors.accent,
                            checkmarkColor = colors.onAccent
                        )
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 52.dp, height = 42.dp)
                            .clip(RoundedCornerShape(VeloRadii.sm))
                            .background(colors.surfaceHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.previewUrl.isNotBlank()) {
                            AsyncImage(
                                model = item.previewUrl,
                                contentDescription = item.fileName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = if (item.isVideoOrAudio) VeloIcons.Video else VeloIcons.Storage,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.fileName,
                            style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                            color = colors.textPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$extLabel • $sizeStr",
                            style = VeloDS.type.monoTabular,
                            color = colors.textSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CaptureAdvancedSheet(
    visible: Boolean,
    info: MediaInfo?,
    audioOnly: Boolean,
    audioFormat: AudioFormat,
    videoContainer: VideoContainer,
    audioBitrateKbps: Int,
    embedArtwork: Boolean,
    selectedSubtitleLang: String?,
    clipEnabled: Boolean,
    fromText: String,
    toText: String,
    extraClips: List<Pair<Int, Int>>,
    clipCheck: ClipValidation?,
    taskFilenameTemplate: String,
    taskSpeedLimitKbps: Int,
    scheduledDelayMinutes: Int,
    requireCharging: Boolean,
    onSelectSubtitle: (String?) -> Unit,
    onSetClipEnabled: (Boolean) -> Unit,
    onClipRangeChange: (Int, Int) -> Unit,
    onFromChange: (String) -> Unit,
    onToChange: (String) -> Unit,
    onSetVideoContainer: (VideoContainer) -> Unit,
    onSetAudioBitrate: (Int) -> Unit,
    onSetEmbedArtwork: (Boolean) -> Unit,
    onAddExtraClip: () -> Unit,
    onRemoveExtraClip: (Int) -> Unit,
    onSelectChapter: (ChapterOption) -> Unit,
    onFilenameTemplateChange: (String) -> Unit,
    onSetSpeedLimit: (Int) -> Unit,
    onSetScheduledDelay: (Int) -> Unit,
    onSetRequireCharging: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val durationSec = info?.durationSec ?: 0
    val isPlaylist = info?.isPlaylist == true

    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text(
            text = str(R.string.capture_advanced_title),
            style = VeloDS.type.headline.copy(fontSize = 19.sp, lineHeight = 26.sp),
            color = colors.textPrimary,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            if (!isPlaylist) {
                val trimSubtitle = if (clipEnabled && clipCheck != null && clipCheck.errorType == null) {
                    "${formatTime(clipCheck.startSec)} – ${formatTime(clipCheck.endSec)}"
                } else if (clipEnabled) {
                    str(R.string.clip_enable)
                } else if (info != null && info.chapters.isNotEmpty()) {
                    str(R.string.capture_chapters_title, info.chapters.size)
                } else {
                    null
                }

                // 1. Trim & Chapters (Collapsed by default)
                VeloCollapsibleCard(
                    title = str(R.string.capture_section_clip_chapters),
                    subtitle = trimSubtitle,
                    leadingIcon = VeloIcons.Clip,
                    defaultExpanded = false,
                    headerTag = "capture_clip_section"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = str(R.string.clip_enable),
                            style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                            color = colors.textPrimary
                        )
                        VeloToggle(
                            checked = clipEnabled,
                            onCheckedChange = onSetClipEnabled,
                            contentDesc = str(R.string.clip_enable),
                            modifier = Modifier.testTag("clip_toggle")
                        )
                    }

                    AnimatedVisibility(visible = clipEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)) {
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
                                        onClipRangeChange(s, e)
                                    },
                                    valueRange = 0f..durationSec.toFloat(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = colors.accent,
                                        activeTrackColor = colors.accent,
                                        inactiveTrackColor = colors.surfaceHighest
                                    ),
                                    modifier = Modifier.testTag("clip_range_slider")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                            ) {
                                VeloTextField(
                                    value = fromText,
                                    onValueChange = onFromChange,
                                    label = str(R.string.clip_from),
                                    placeholder = "0:00",
                                    numeric = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("clip_from_input")
                                )
                                VeloTextField(
                                    value = toText,
                                    onValueChange = onToChange,
                                    label = str(R.string.clip_to),
                                    placeholder = "1:30",
                                    numeric = true,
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
                                        style = VeloDS.type.monoTabular,
                                        color = colors.textSecondary
                                    )
                                    if (clipLen > 0) {
                                        Text(
                                            text = str(R.string.clip_selected_range, formatTime(clipLen)),
                                            style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.accent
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
                            if (clipErrText != null && (fromText.isNotBlank() || toText.isNotBlank())) {
                                Text(
                                    text = clipErrText,
                                    style = VeloDS.type.caption,
                                    color = colors.danger
                                )
                            }

                            if (durationSec > 0) {
                                VeloButton(
                                    text = str(R.string.clip_add_extra_segment),
                                    leadingIcon = VeloIcons.Add,
                                    variant = VeloButtonVariant.Secondary,
                                    fillWidth = true,
                                    onClick = onAddExtraClip,
                                    modifier = Modifier.testTag("add_extra_clip_button")
                                )
                                if (extraClips.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                                    ) {
                                        extraClips.forEachIndexed { idx, (s, e) ->
                                            VeloChip(
                                                label = "${formatTime(s)}-${formatTime(e)} ✕",
                                                selected = true,
                                                numeric = true,
                                                onClick = { onRemoveExtraClip(idx) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (info != null && info.chapters.isNotEmpty()) {
                        Text(
                            text = str(R.string.capture_chapters_title, info.chapters.size),
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                        ) {
                            info.chapters.take(15).forEach { chapter ->
                                VeloChip(
                                    label = "${chapter.title.take(24)} (${formatTime(chapter.startSec)})",
                                    selected = false,
                                    onClick = { onSelectChapter(chapter) }
                                )
                            }
                        }
                    }
                }
            }

            CaptureAdvancedPhase5Sections(
                info = info,
                audioOnly = audioOnly,
                audioFormat = audioFormat,
                videoContainer = videoContainer,
                audioBitrateKbps = audioBitrateKbps,
                embedArtwork = embedArtwork,
                selectedSubtitleLang = selectedSubtitleLang,
                onSelectSubtitle = onSelectSubtitle,
                taskFilenameTemplate = taskFilenameTemplate,
                taskSpeedLimitKbps = taskSpeedLimitKbps,
                scheduledDelayMinutes = scheduledDelayMinutes,
                requireCharging = requireCharging,
                onSetVideoContainer = onSetVideoContainer,
                onSetAudioBitrate = onSetAudioBitrate,
                onSetEmbedArtwork = onSetEmbedArtwork,
                onFilenameTemplateChange = onFilenameTemplateChange,
                onSetSpeedLimit = onSetSpeedLimit,
                onSetScheduledDelay = onSetScheduledDelay,
                onSetRequireCharging = onSetRequireCharging
            )
        }

        Box(
            modifier = Modifier.fillMaxWidth().background(colors.surface).padding(top = 8.dp)
        ) {
        VeloButton(
            text = str(R.string.action_done),
            leadingIcon = VeloIcons.Check,
            onClick = onDismiss,
            variant = VeloButtonVariant.Primary,
            fillWidth = true,
            modifier = Modifier.testTag("capture_advanced_done_button")
        )
        }
    }
}
