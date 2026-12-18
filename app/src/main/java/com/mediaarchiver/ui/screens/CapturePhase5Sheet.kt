package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.domain.FilenameTemplateFormatter
import com.mediaarchiver.domain.SmartReason
import com.mediaarchiver.domain.SmartRecommendation
import com.mediaarchiver.engine.ChapterOption
import com.mediaarchiver.engine.MediaInfo
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloCollapsibleCard
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSegmentItem
import com.mediaarchiver.ui.designsystem.VeloSegmentedControl
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.designsystem.VeloToggle
import com.mediaarchiver.ui.theme.str

@Composable
internal fun SmartQualityBanner(
    advice: SmartRecommendation,
    selectedHeight: Int,
    onApply: () -> Unit
) {
    val colors = VeloDS.colors
    val reasonLabel = when (advice.reason) {
        SmartReason.LOW_STORAGE -> str(R.string.smart_reason_low_storage, advice.freeSpaceMb)
        SmartReason.LOW_BATTERY -> str(R.string.smart_reason_low_battery, advice.batteryPercent)
        SmartReason.METERED_CELLULAR -> str(R.string.smart_reason_metered)
        SmartReason.CHARGING_HIGH_SPEED -> str(R.string.smart_reason_charging)
        SmartReason.OPTIMAL_WIFI -> str(R.string.smart_reason_wifi)
    }
    val alreadyMatched = selectedHeight == advice.recommendedMaxHeight

    VeloBentoCard(
        tone = VeloCardTone.Elevated,
        neonColor = colors.accent,
        contentPadding = PaddingValues(horizontal = VeloSpacing.sm, vertical = VeloSpacing.xs),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("smart_quality_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(VeloRadii.sm))
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = VeloIcons.Smart,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = str(R.string.smart_advice_title, "${advice.recommendedMaxHeight}p"),
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
                Text(
                    text = reasonLabel,
                    style = VeloDS.type.caption,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!alreadyMatched) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.accent)
                        .clickable(onClick = onApply)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("smart_advice_apply")
                ) {
                    Text(
                        text = str(R.string.smart_advice_apply),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                        color = colors.onAccent
                    )
                }
            } else {
                Icon(
                    imageVector = VeloIcons.Check,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CaptureAdvancedPhase5Sections(
    info: MediaInfo?,
    audioOnly: Boolean,
    audioFormat: AudioFormat,
    videoContainer: VideoContainer,
    audioBitrateKbps: Int,
    embedArtwork: Boolean,
    selectedSubtitleLang: String?,
    onSelectSubtitle: (String?) -> Unit,
    taskFilenameTemplate: String,
    taskSpeedLimitKbps: Int,
    scheduledDelayMinutes: Int,
    requireCharging: Boolean,
    onSetVideoContainer: (VideoContainer) -> Unit,
    onSetAudioBitrate: (Int) -> Unit,
    onSetEmbedArtwork: (Boolean) -> Unit,
    onFilenameTemplateChange: (String) -> Unit,
    onSetSpeedLimit: (Int) -> Unit,
    onSetScheduledDelay: (Int) -> Unit,
    onSetRequireCharging: (Boolean) -> Unit
) {
    val colors = VeloDS.colors

    val formatSummary = listOfNotNull(
        if (!audioOnly) videoContainer.label else if (audioFormat != AudioFormat.FLAC) "${audioBitrateKbps} kbps" else audioFormat.label,
        if (embedArtwork) str(R.string.settings_embed_artwork) else null,
        selectedSubtitleLang?.uppercase()
    ).joinToString(" • ")

    // 2. Format, Subtitles & Conversion (Collapsed by default)
    VeloCollapsibleCard(
        title = str(R.string.capture_section_format_subs),
        subtitle = formatSummary,
        leadingIcon = VeloIcons.Convert,
        defaultExpanded = false,
        headerTag = "capture_format_section"
    ) {
        if (!audioOnly) {
            Text(
                text = str(R.string.settings_video_container),
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary
            )
            VeloSegmentedControl(
                items = VideoContainer.entries.map {
                    VeloSegmentItem(it, it.label, "container_${it.ext}")
                },
                selected = videoContainer,
                onSelect = onSetVideoContainer
            )
        } else if (audioFormat != AudioFormat.FLAC) {
            Text(
                text = str(R.string.settings_audio_bitrate),
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary
            )
            VeloSegmentedControl(
                items = listOf(
                    VeloSegmentItem(128, "128k", "bitrate_128"),
                    VeloSegmentItem(192, "192k", "bitrate_192"),
                    VeloSegmentItem(320, "320k", "bitrate_320")
                ),
                selected = audioBitrateKbps,
                onSelect = onSetAudioBitrate
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = str(R.string.settings_embed_artwork),
                    style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary
                )
                Text(
                    text = str(R.string.settings_embed_artwork_sub),
                    style = VeloDS.type.caption,
                    color = colors.textSecondary
                )
            }
            VeloToggle(
                checked = embedArtwork,
                onCheckedChange = onSetEmbedArtwork,
                contentDesc = str(R.string.settings_embed_artwork),
                modifier = Modifier.testTag("capture_embed_artwork_toggle")
            )
        }

        if (!audioOnly && info != null && info.subtitles.isNotEmpty()) {
            Text(
                text = str(R.string.subtitles_title),
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                VeloChip(
                    label = str(R.string.subtitles_none),
                    selected = selectedSubtitleLang == null,
                    onClick = { onSelectSubtitle(null) }
                )
                info.subtitles.forEach { sub ->
                    VeloChip(
                        label = sub.label,
                        selected = selectedSubtitleLang == sub.langCode,
                        onClick = { onSelectSubtitle(sub.langCode) }
                    )
                }
            }
        }
    }

    val scheduleSummary = listOfNotNull(
        if (scheduledDelayMinutes > 0) "+${scheduledDelayMinutes}m" else str(R.string.schedule_now),
        if (requireCharging) str(R.string.schedule_charging_badge) else null,
        if (taskSpeedLimitKbps > 0) "${taskSpeedLimitKbps} KB/s" else str(R.string.speed_limit_unlimited)
    ).joinToString(" • ")

    // 3. Schedule & Speed Limit (Collapsed by default)
    VeloCollapsibleCard(
        title = str(R.string.capture_section_schedule_speed),
        subtitle = scheduleSummary,
        leadingIcon = VeloIcons.Schedule,
        defaultExpanded = false,
        headerTag = "capture_schedule_section"
    ) {
        Text(
            text = str(R.string.capture_schedule_title),
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            listOf(
                0 to str(R.string.schedule_now),
                15 to str(R.string.schedule_in_15m),
                60 to str(R.string.schedule_in_1h),
                180 to str(R.string.schedule_in_3h)
            ).forEach { (mins, label) ->
                VeloChip(
                    label = label,
                    selected = scheduledDelayMinutes == mins,
                    onClick = { onSetScheduledDelay(mins) },
                    modifier = Modifier.testTag("schedule_delay_$mins")
                )
            }
        }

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
                    imageVector = VeloIcons.Charging,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = str(R.string.schedule_charging_only),
                    style = VeloDS.type.body,
                    color = colors.textPrimary
                )
            }
            VeloToggle(
                checked = requireCharging,
                onCheckedChange = onSetRequireCharging,
                contentDesc = str(R.string.schedule_charging_only),
                modifier = Modifier.testTag("capture_charging_only_toggle")
            )
        }

        Text(
            text = str(R.string.speed_limit_title),
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            listOf(
                0 to str(R.string.speed_limit_unlimited),
                512 to "512 KB/s",
                1024 to "1 MB/s",
                3072 to "3 MB/s"
            ).forEach { (kbps, label) ->
                VeloChip(
                    label = label,
                    selected = taskSpeedLimitKbps == kbps,
                    numeric = kbps > 0,
                    onClick = { onSetSpeedLimit(kbps) }
                )
            }
        }
    }

    // 4. Custom Filename Template (Collapsed by default)
    VeloCollapsibleCard(
        title = str(R.string.capture_section_template),
        subtitle = taskFilenameTemplate.ifBlank { "{platform}_{title}_{quality}" },
        leadingIcon = VeloIcons.Template,
        defaultExpanded = false,
        headerTag = "capture_template_section"
    ) {
        VeloTextField(
            value = taskFilenameTemplate,
            onValueChange = onFilenameTemplateChange,
            label = str(R.string.template_override_label),
            placeholder = "{platform}_{title}_{quality}",
            leadingIcon = VeloIcons.Template,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("capture_filename_template_input")
        )
        if (taskFilenameTemplate.isNotBlank()) {
            val sample = remember(taskFilenameTemplate, info?.title, info?.platform) {
                FilenameTemplateFormatter.formatFilename(
                    template = taskFilenameTemplate,
                    title = info?.title ?: "Sample",
                    platform = info?.platform ?: if (com.mediaarchiver.BuildConfig.IS_PLAY_EDITION) "Archive" else "YouTube",
                    channel = info?.uploader ?: "Channel",
                    quality = "1080p",
                    id = info?.mediaId ?: "id"
                )
            }
            Text(
                text = sample,
                style = VeloDS.type.monoTabular,
                color = colors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SubscribeFeedDialog(
    visible: Boolean,
    feedTitle: String,
    defaultAudioOnly: Boolean,
    onConfirm: (autoDownload: Boolean, keywordFilter: String, audioOnly: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    var autoDownload by remember(visible) { mutableStateOf(true) }
    var audioOnly by remember(visible, defaultAudioOnly) { mutableStateOf(defaultAudioOnly) }
    var keywordRule by remember(visible) { mutableStateOf("") }

    VeloDialog(
        visible = visible,
        onDismiss = onDismiss,
        title = str(R.string.sub_add_title),
        confirmLabel = str(R.string.sub_subscribe_btn),
        onConfirm = {
            onConfirm(autoDownload, keywordRule, audioOnly)
            onDismiss()
        },
        dismissLabel = str(R.string.action_cancel)
    ) {
        Text(
            text = feedTitle,
            style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
            color = colors.accent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        VeloTextField(
            value = keywordRule,
            onValueChange = { keywordRule = it },
            label = str(R.string.sub_keyword_label),
            placeholder = str(R.string.sub_keyword_hint),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = str(R.string.sub_auto_download),
                style = VeloDS.type.body,
                color = colors.textPrimary
            )
            VeloToggle(
                checked = autoDownload,
                onCheckedChange = { autoDownload = it },
                contentDesc = str(R.string.sub_auto_download)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = str(R.string.sub_audio_only),
                style = VeloDS.type.body,
                color = colors.textPrimary
            )
            VeloToggle(
                checked = audioOnly,
                onCheckedChange = { audioOnly = it },
                contentDesc = str(R.string.sub_audio_only)
            )
        }
    }
}
