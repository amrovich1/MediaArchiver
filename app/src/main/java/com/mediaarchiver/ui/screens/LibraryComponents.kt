@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.mediaarchiver.ui.screens

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mediaarchiver.R
import com.mediaarchiver.data.db.CollectionEntity
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.EngineKind
import com.mediaarchiver.data.db.TagEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.engine.detectPlatform
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloCollapsibleCard
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.DateFilterPreset
import com.mediaarchiver.ui.viewmodel.DateUnit
import com.mediaarchiver.ui.viewmodel.LibraryFilter
import com.mediaarchiver.ui.viewmodel.LibraryFilterState
import com.mediaarchiver.ui.viewmodel.LibraryGrouping
import com.mediaarchiver.ui.viewmodel.LibrarySort
import java.text.DateFormat
import java.util.Date

internal data class LibrarySharedKey(
    val taskId: Long,
    val part: String
)

@Composable
internal fun LibraryGroupingRow(
    selected: LibraryGrouping,
    onSelect: (LibraryGrouping) -> Unit
) {
    val items = listOf(
        LibraryGrouping.NONE to str(R.string.library_group_none),
        LibraryGrouping.DATE to str(R.string.library_group_date),
        LibraryGrouping.PLATFORM to str(R.string.library_group_platform),
        LibraryGrouping.CHANNEL to str(R.string.library_group_channel)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (mode, label) ->
            VeloChip(
                label = label,
                selected = selected == mode,
                onClick = { onSelect(mode) },
                modifier = Modifier.testTag("library_group_${mode.name.lowercase()}")
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SharedTransitionScope.LibraryTaskBentoCard(
    task: DownloadTaskEntity,
    taskTags: List<TagEntity>,
    animatedVisibilityScope: AnimatedVisibilityScope,
    selected: Boolean,
    selectionMode: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlay: () -> Unit,
    onCopyLink: () -> Unit,
    onRedownload: () -> Unit,
    onRenameRequest: () -> Unit = {},
    onDeleteRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val haptics = LocalHapticFeedback.current
    val isFailed = task.status == TaskStatus.FAILED
    val statusColor = if (isFailed) colors.danger else colors.accent
    val statusText = if (isFailed) str(R.string.phase_failed) else str(R.string.phase_completed)
    val platformName = task.platform.ifBlank { detectPlatform(task.url) }
    val timestamp = if (task.completedAt > 0L) task.completedAt else task.createdAt
    val dateLabel = remember(timestamp) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(timestamp))
    }

    val shape = RoundedCornerShape(VeloRadii.lg)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) VeloDS.sections.library.soft(colors.isDark) else colors.surface)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) VeloDS.sections.library.primary else colors.hairline, shape)
            .combinedClickable(
                onClick = { if (selectionMode) onLongPress() else onTap() },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
            )
            .padding(VeloSpacing.sm)
            .testTag("library_card_${task.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .sharedBounds(
                        sharedContentState = rememberSharedContentState(
                            key = LibrarySharedKey(task.id, "thumb")
                        ),
                        animatedVisibilityScope = animatedVisibilityScope
                    )
                    .size(width = 92.dp, height = 62.dp)
                    .clip(RoundedCornerShape(VeloRadii.md))
                    .background(colors.surfaceHigh),
                contentAlignment = Alignment.Center
            ) {
                if (task.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = task.thumbnailUrl,
                        contentDescription = task.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (task.isAudioOnly) VeloIcons.Audio else VeloIcons.Video,
                        contentDescription = null,
                        tint = statusColor
                    )
                }

                if (selected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.accent.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(colors.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = VeloIcons.Check,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else if (task.durationSec > 0 && !isFailed) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = formatTime(task.durationSec),
                            style = VeloDS.type.monoTabular,
                            color = Color.White
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = task.title,
                        style = VeloDS.type.title,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .sharedElement(
                                sharedContentState = rememberSharedContentState(
                                    key = LibrarySharedKey(task.id, "title")
                                ),
                                animatedVisibilityScope = animatedVisibilityScope
                            )
                    )
                    if (!selectionMode) {
                        val favScale = remember { androidx.compose.animation.core.Animatable(1f) }
                        val reduceMotionFav = com.mediaarchiver.ui.designsystem.VeloDS.reduceMotion
                        androidx.compose.runtime.LaunchedEffect(task.isFavorite) {
                            if (task.isFavorite && !reduceMotionFav) {
                                favScale.snapTo(1.38f)
                                favScale.animateTo(1f, com.mediaarchiver.ui.designsystem.VeloMotion.popSpring(false))
                            }
                        }
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleFavorite()
                            },
                            modifier = Modifier.testTag("fav_task_${task.id}")
                        ) {
                            Icon(
                                imageVector = if (task.isFavorite) VeloIcons.Favorite else VeloIcons.FavoriteBorder,
                                contentDescription = str(R.string.filter_favorites),
                                tint = if (task.isFavorite) com.mediaarchiver.ui.designsystem.VeloDS.sections.library.primary else colors.textMuted,
                                modifier = Modifier
                                    .size(19.dp)
                                    .graphicsLayer { scaleX = favScale.value; scaleY = favScale.value }
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(statusColor.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isFailed) statusText else platformName,
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = statusColor
                        )
                    }

                    val metaParts = buildList {
                        val badge = when {
                            task.isAudioOnly -> task.targetFormat.uppercase()
                            task.engineKind == EngineKind.DIRECT || task.maxHeight <= 0 ->
                                task.targetFormat.uppercase().ifBlank { "FILE" }
                            else -> "${task.maxHeight}p"
                        }
                        add(badge)
                        if (task.fileSizeBytes > 0) add(formatBytes(task.fileSizeBytes))
                        if (task.hasClip) add("${formatTime(task.clipStartSec)}-${formatTime(task.clipEndSec)}")
                    }
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = VeloDS.type.monoTabular,
                        color = colors.textSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = buildString {
                        append(dateLabel)
                        if (task.isFromPlaylist) append(" • ${task.playlistTitle}")
                    },
                    style = VeloDS.type.caption,
                    color = colors.textMuted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                if (taskTags.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        taskTags.take(2).forEach { tag ->
                            val dotColor = Color(tag.colorHex)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(VeloRadii.pill))
                                    .background(colors.surfaceHigh)
                                    .border(0.75.dp, dotColor.copy(alpha = 0.5f), RoundedCornerShape(VeloRadii.pill))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Text(
                                    text = tag.name,
                                    style = VeloDS.type.caption,
                                    color = colors.textSecondary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (taskTags.size > 2) {
                            Text(
                                text = "+${taskTags.size - 2}",
                                style = VeloDS.type.monoTabular,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }
        }

        if (isFailed && task.errorMessage.isNotBlank()) {
            Text(
                text = task.errorMessage,
                style = VeloDS.type.caption,
                color = colors.danger,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!selectionMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isNonAvDirect = task.engineKind == EngineKind.DIRECT &&
                    !task.mimeType.startsWith("video/", ignoreCase = true) &&
                    !task.mimeType.startsWith("audio/", ignoreCase = true)
                if (!isFailed) {
                    VeloButton(
                        text = if (isNonAvDirect) str(R.string.action_open_file) else str(R.string.action_play),
                        leadingIcon = if (isNonAvDirect) VeloIcons.Folder else VeloIcons.Play,
                        variant = VeloButtonVariant.Primary,
                        accentColor = VeloDS.sections.library.primary,
                        onClick = onPlay,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("play_task_${task.id}")
                    )
                } else {
                    VeloButton(
                        text = if (task.downloadedBytes > 0L) str(R.string.action_retry_resume)
                        else str(R.string.action_redownload),
                        leadingIcon = VeloIcons.Refresh,
                        variant = VeloButtonVariant.Secondary,
                        onClick = onRedownload,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("redownload_task_${task.id}")
                    )
                }

                if (!isFailed && !task.outputUri.isNullOrBlank()) {
                    IconButton(
                        onClick = onRenameRequest,
                        modifier = Modifier.testTag("rename_task_${task.id}")
                    ) {
                        Icon(
                            imageVector = VeloIcons.Rename,
                            contentDescription = str(R.string.rename_file_title),
                            tint = colors.textSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onCopyLink,
                    modifier = Modifier.testTag("copy_task_${task.id}")
                ) {
                    Icon(
                        imageVector = VeloIcons.Copy,
                        contentDescription = str(R.string.action_copy_url),
                        tint = colors.textSecondary
                    )
                }
                IconButton(
                    onClick = onDeleteRequest,
                    modifier = Modifier.testTag("delete_task_${task.id}")
                ) {
                    Icon(
                        imageVector = VeloIcons.Delete,
                        contentDescription = str(R.string.action_remove),
                        tint = colors.danger
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SharedTransitionScope.LibraryGridBentoCard(
    task: DownloadTaskEntity,
    taskTags: List<TagEntity>,
    animatedVisibilityScope: AnimatedVisibilityScope,
    selected: Boolean,
    selectionMode: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val haptics = LocalHapticFeedback.current
    val isFailed = task.status == TaskStatus.FAILED
    val platformName = task.platform.ifBlank { detectPlatform(task.url) }
    val shape = RoundedCornerShape(VeloRadii.lg)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) VeloDS.sections.library.soft(colors.isDark) else colors.surface)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) VeloDS.sections.library.primary else colors.hairline, shape)
            .combinedClickable(
                onClick = { if (selectionMode) onLongPress() else onTap() },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
            )
            .testTag("library_grid_card_${task.id}")
    ) {
        Box(
            modifier = Modifier
                .sharedBounds(
                    sharedContentState = rememberSharedContentState(
                        key = LibrarySharedKey(task.id, "thumb")
                    ),
                    animatedVisibilityScope = animatedVisibilityScope
                )
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .background(colors.surfaceHigh),
            contentAlignment = Alignment.Center
        ) {
            if (task.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = task.thumbnailUrl,
                    contentDescription = task.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = if (task.isAudioOnly) VeloIcons.Audio else VeloIcons.Video,
                    contentDescription = null,
                    tint = if (isFailed) colors.danger else colors.accent
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.accent.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(colors.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = VeloIcons.Check,
                            contentDescription = null,
                            tint = colors.onAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else if (!isFailed && !selectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .minimumInteractiveComponentSize()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            role = androidx.compose.ui.semantics.Role.Button
                        ) { onPlay() }
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 32.dp, height = 34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(bottom = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(VeloDS.sections.library.primary)
                                .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = VeloIcons.Play,
                                contentDescription = str(R.string.action_play),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (task.isFavorite && !selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = VeloIcons.Favorite,
                        contentDescription = str(R.string.filter_favorites),
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            if (task.durationSec > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = formatTime(task.durationSec),
                        style = VeloDS.type.monoTabular,
                        color = Color.White
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = task.title,
                style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.sharedElement(
                    sharedContentState = rememberSharedContentState(
                        key = LibrarySharedKey(task.id, "title")
                    ),
                    animatedVisibilityScope = animatedVisibilityScope
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        append(platformName)
                        append(" • ")
                        append(
                            when {
                                task.isAudioOnly -> task.targetFormat.uppercase()
                                task.engineKind == EngineKind.DIRECT || task.maxHeight <= 0 ->
                                    task.targetFormat.uppercase().ifBlank { "FILE" }
                                else -> "${task.maxHeight}p"
                            }
                        )
                    },
                    style = VeloDS.type.caption,
                    color = if (isFailed) colors.danger else colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (taskTags.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        taskTags.take(3).forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(tag.colorHex))
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryFiltersSheet(
    visible: Boolean,
    filterState: LibraryFilterState,
    availablePlatforms: List<String>,
    collections: List<CollectionEntity>,
    tags: List<TagEntity>,
    onDismiss: () -> Unit,
    onStatusChange: (LibraryFilter) -> Unit,
    onPlaylistOnlyChange: (Boolean) -> Unit,
    onFavoriteOnlyChange: (Boolean) -> Unit,
    onCollectionChange: (Long?) -> Unit,
    onTagChange: (Long?) -> Unit,
    onOpenOrgManager: () -> Unit,
    onPlatformChange: (String?) -> Unit,
    onDatePresetChange: (DateFilterPreset) -> Unit,
    onCustomDateAmountChange: (Int) -> Unit,
    onCustomDateUnitChange: (DateUnit) -> Unit,
    onSortChange: (LibrarySort) -> Unit,
    onReset: () -> Unit
) {
    val colors = VeloDS.colors
    var customAmountText by remember(filterState.customDateAmount) {
        mutableStateOf(filterState.customDateAmount.toString())
    }

    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = str(R.string.library_filters_title),
                style = VeloDS.type.headline,
                color = colors.textPrimary
            )
            VeloButton(
                text = str(R.string.filter_reset_all),
                variant = VeloButtonVariant.Ghost,
                onClick = onReset,
                modifier = Modifier.testTag("sheet_reset_filters")
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            // 1. Type & Status (Collapsed by default)
            VeloCollapsibleCard(
                title = str(R.string.filter_section_type),
                subtitle = filterState.statusFilter.name.lowercase().replaceFirstChar { it.uppercase() },
                leadingIcon = VeloIcons.Tune,
                defaultExpanded = false,
                headerTag = "filter_section_type_card"
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    listOf(
                        LibraryFilter.ALL to str(R.string.filter_all),
                        LibraryFilter.COMPLETED to str(R.string.filter_completed),
                        LibraryFilter.FAILED to str(R.string.filter_failed),
                        LibraryFilter.VIDEO to str(R.string.filter_video),
                        LibraryFilter.AUDIO to str(R.string.filter_audio),
                        LibraryFilter.CLIPPED to str(R.string.filter_clipped),
                        LibraryFilter.PRIVATE_VAULT to str(R.string.filter_private_vault)
                    ).forEach { (item, label) ->
                        VeloChip(
                            label = label,
                            selected = filterState.statusFilter == item,
                            leadingIcon = if (item == LibraryFilter.PRIVATE_VAULT) VeloIcons.Privacy else null,
                            onClick = { onStatusChange(item) },
                            modifier = Modifier.testTag("sheet_filter_${item.name.lowercase()}")
                        )
                    }
                    VeloChip(
                        label = str(R.string.filter_playlists_only),
                        selected = filterState.playlistOnly,
                        leadingIcon = VeloIcons.Playlist,
                        onClick = { onPlaylistOnlyChange(!filterState.playlistOnly) },
                        modifier = Modifier.testTag("filter_playlists_only")
                    )
                    VeloChip(
                        label = str(R.string.filter_favorites),
                        selected = filterState.favoriteOnly,
                        leadingIcon = VeloIcons.Favorite,
                        onClick = { onFavoriteOnlyChange(!filterState.favoriteOnly) },
                        modifier = Modifier.testTag("filter_favorites_only")
                    )
                }
            }

            // 2. Collections & Tags (Collapsed by default)
            val orgSub = listOfNotNull(
                collections.firstOrNull { it.id == filterState.selectedCollectionId }?.name,
                tags.firstOrNull { it.id == filterState.selectedTagId }?.name
            ).joinToString(" • ").ifBlank { null }

            VeloCollapsibleCard(
                title = str(R.string.org_collections_title),
                subtitle = orgSub,
                leadingIcon = VeloIcons.Folder,
                defaultExpanded = false,
                headerTag = "filter_section_org_card",
                trailingHeaderContent = {
                    Text(
                        text = str(R.string.org_manage_btn),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.accent,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(VeloRadii.sm))
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null,
                                role = androidx.compose.ui.semantics.Role.Button,
                                onClick = onOpenOrgManager
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("filters_manage_org_button")
                    )
                }
            ) {
                if (collections.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        VeloChip(
                            label = str(R.string.filter_all),
                            selected = filterState.selectedCollectionId == null,
                            onClick = { onCollectionChange(null) }
                        )
                        collections.forEach { col ->
                            VeloChip(
                                label = col.name,
                                selected = filterState.selectedCollectionId == col.id,
                                leadingIcon = VeloIcons.Folder,
                                onClick = {
                                    onCollectionChange(
                                        if (filterState.selectedCollectionId == col.id) null else col.id
                                    )
                                }
                            )
                        }
                    }
                }
                if (tags.isNotEmpty()) {
                    Text(
                        text = str(R.string.org_tags_title),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        VeloChip(
                            label = str(R.string.filter_all),
                            selected = filterState.selectedTagId == null,
                            onClick = { onTagChange(null) }
                        )
                        tags.forEach { tag ->
                            VeloChip(
                                label = tag.name,
                                selected = filterState.selectedTagId == tag.id,
                                leadingIcon = VeloIcons.Label,
                                onClick = {
                                    onTagChange(
                                        if (filterState.selectedTagId == tag.id) null else tag.id
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // 3. Source Platform (Collapsed by default)
            VeloCollapsibleCard(
                title = str(R.string.filter_section_platform),
                subtitle = filterState.selectedPlatform ?: str(R.string.filter_platform_all),
                leadingIcon = VeloIcons.Public,
                defaultExpanded = false,
                headerTag = "filter_section_platform_card"
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    VeloChip(
                        label = str(R.string.filter_platform_all),
                        selected = filterState.selectedPlatform == null,
                        onClick = { onPlatformChange(null) },
                        modifier = Modifier.testTag("filter_platform_all")
                    )
                    availablePlatforms.forEach { platform ->
                        VeloChip(
                            label = platform,
                            selected = filterState.selectedPlatform.equals(platform, ignoreCase = true),
                            onClick = { onPlatformChange(platform) },
                            modifier = Modifier.testTag("filter_platform_$platform")
                        )
                    }
                }
            }

            // 4. Date Range (Collapsed by default)
            VeloCollapsibleCard(
                title = str(R.string.filter_section_date),
                subtitle = when (filterState.datePreset) {
                    DateFilterPreset.ALL -> str(R.string.filter_date_any)
                    DateFilterPreset.LAST_24H -> str(R.string.filter_date_24h)
                    DateFilterPreset.LAST_7D -> str(R.string.filter_date_7d)
                    DateFilterPreset.LAST_30D -> str(R.string.filter_date_30d)
                    DateFilterPreset.LAST_YEAR -> str(R.string.filter_date_1y)
                    DateFilterPreset.CUSTOM -> str(R.string.filter_date_custom)
                },
                leadingIcon = VeloIcons.Schedule,
                defaultExpanded = false,
                headerTag = "filter_section_date_card"
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    listOf(
                        DateFilterPreset.ALL to str(R.string.filter_date_any),
                        DateFilterPreset.LAST_24H to str(R.string.filter_date_24h),
                        DateFilterPreset.LAST_7D to str(R.string.filter_date_7d),
                        DateFilterPreset.LAST_30D to str(R.string.filter_date_30d),
                        DateFilterPreset.LAST_YEAR to str(R.string.filter_date_1y),
                        DateFilterPreset.CUSTOM to str(R.string.filter_date_custom)
                    ).forEach { (preset, label) ->
                        VeloChip(
                            label = label,
                            selected = filterState.datePreset == preset,
                            onClick = { onDatePresetChange(preset) },
                            modifier = Modifier.testTag("filter_date_${preset.name.lowercase()}")
                        )
                    }
                }

                if (filterState.datePreset == DateFilterPreset.CUSTOM) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VeloTextField(
                            value = customAmountText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(4)
                                customAmountText = digits
                                val parsed = digits.toIntOrNull()
                                if (parsed != null && parsed > 0) {
                                    onCustomDateAmountChange(parsed)
                                }
                            },
                            placeholder = str(R.string.filter_date_last_n),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .width(96.dp)
                                .testTag("filter_custom_date_amount")
                        )
                        listOf(
                            DateUnit.DAYS to str(R.string.date_unit_days),
                            DateUnit.MONTHS to str(R.string.date_unit_months),
                            DateUnit.YEARS to str(R.string.date_unit_years)
                        ).forEach { (unit, label) ->
                            VeloChip(
                                label = label,
                                selected = filterState.customDateUnit == unit,
                                onClick = { onCustomDateUnitChange(unit) },
                                modifier = Modifier.testTag("filter_date_unit_${unit.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // 5. Sort Order (Collapsed by default)
            VeloCollapsibleCard(
                title = str(R.string.filter_section_sort),
                subtitle = when (filterState.sort) {
                    LibrarySort.NEWEST -> str(R.string.sort_newest)
                    LibrarySort.OLDEST -> str(R.string.sort_oldest)
                    LibrarySort.LARGEST -> str(R.string.sort_largest)
                    LibrarySort.TITLE -> str(R.string.sort_title)
                },
                leadingIcon = VeloIcons.ListView,
                defaultExpanded = false,
                headerTag = "filter_section_sort_card"
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    listOf(
                        LibrarySort.NEWEST to str(R.string.sort_newest),
                        LibrarySort.OLDEST to str(R.string.sort_oldest),
                        LibrarySort.LARGEST to str(R.string.sort_largest),
                        LibrarySort.TITLE to str(R.string.sort_title)
                    ).forEach { (sort, label) ->
                        VeloChip(
                            label = label,
                            selected = filterState.sort == sort,
                            onClick = { onSortChange(sort) },
                            modifier = Modifier.testTag("filter_sort_${sort.name.lowercase()}")
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        VeloButton(
            text = str(R.string.action_apply_filters),
            leadingIcon = VeloIcons.Check,
            variant = VeloButtonVariant.Primary,
            accentColor = VeloDS.sections.library.primary,
            fillWidth = true,
            onClick = onDismiss,
            modifier = Modifier.testTag("filters_sheet_apply_button")
        )
    }
}

@Composable
internal fun LibraryDeleteSheet(
    visible: Boolean,
    title: String,
    hasMediaFiles: Boolean,
    onDeleteWithFiles: () -> Unit,
    onDeleteHistoryOnly: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text(
            text = title,
            style = VeloDS.type.title,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (hasMediaFiles) {
            VeloButton(
                text = str(R.string.action_delete_file),
                variant = VeloButtonVariant.Destructive,
                fillWidth = true,
                onClick = onDeleteWithFiles,
                modifier = Modifier.testTag("delete_file_and_history")
            )
        }
        VeloButton(
            text = str(R.string.action_move_to_trash),
            leadingIcon = VeloIcons.Restore,
            variant = VeloButtonVariant.Secondary,
            fillWidth = true,
            onClick = onDeleteHistoryOnly,
            modifier = Modifier.testTag("delete_history_only")
        )
    }
}
