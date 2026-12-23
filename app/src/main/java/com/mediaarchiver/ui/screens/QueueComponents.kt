package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mediaarchiver.R
import com.mediaarchiver.TaskTelemetry
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.EngineKind
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.domain.ErrorCategory
import com.mediaarchiver.domain.ErrorDiagnostics
import com.mediaarchiver.domain.RecoveryAction
import com.mediaarchiver.engine.detectPlatform
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSegmentProgressBar
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.theme.str

@Composable
internal fun QueueControlStrip(
    downloadingCount: Int,
    queuedCount: Int,
    pausedCount: Int,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onDeleteAll: () -> Unit
) {
    val colors = VeloDS.colors
    VeloBentoCard(
        tone = VeloCardTone.Elevated,
        contentPadding = PaddingValues(horizontal = VeloSpacing.sm, vertical = VeloSpacing.xs),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("queue_control_strip")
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
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.accentSoft)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = str(R.string.queue_summary_counts, downloadingCount, queuedCount + pausedCount),
                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.accent
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TactileQueueCircleButton(
                    icon = VeloIcons.Pause,
                    contentDescription = str(R.string.queue_pause_all),
                    tint = colors.textPrimary,
                    bg = colors.surface,
                    lipColor = if (colors.isDark) androidx.compose.ui.graphics.Color(0xFF0F172A) else androidx.compose.ui.graphics.Color(0xFFCBD5E1),
                    borderColor = colors.hairline,
                    onClick = onPauseAll,
                    testTag = "queue_pause_all"
                )
                TactileQueueCircleButton(
                    icon = VeloIcons.Play,
                    contentDescription = str(R.string.queue_resume_all),
                    tint = colors.accent,
                    bg = colors.surface,
                    lipColor = if (colors.isDark) androidx.compose.ui.graphics.Color(0xFF0F172A) else androidx.compose.ui.graphics.Color(0xFFCBD5E1),
                    borderColor = colors.accent.copy(alpha = 0.45f),
                    onClick = onResumeAll,
                    testTag = "queue_resume_all"
                )
                TactileQueueCircleButton(
                    icon = VeloIcons.DeleteSweep,
                    contentDescription = str(R.string.queue_delete_all),
                    tint = colors.danger,
                    bg = colors.dangerSoft,
                    lipColor = colors.danger.copy(alpha = 0.38f),
                    borderColor = colors.danger.copy(alpha = 0.35f),
                    isDestructive = true,
                    onClick = onDeleteAll,
                    testTag = "queue_clear_all_button"
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QueueTaskBentoCard(
    task: DownloadTaskEntity,
    telemetry: TaskTelemetry? = null,
    canReorder: Boolean,
    onTogglePauseResume: () -> Unit,
    onMoveTop: () -> Unit,
    onDragReorderStep: (Int) -> Unit,
    onOpenOptions: () -> Unit,
    onRefreshLink: () -> Unit = {},
    onRetryNow: () -> Unit = {},
    onRetryLowerQuality: () -> Unit = {},
    onOpenBrowser: (url: String, domain: String?, isLoginFocus: Boolean) -> Unit = { _, _, _ -> },
    onOpenStorageSettings: () -> Unit = {},
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val haptics = rememberVeloHaptics()
    val density = LocalDensity.current
    val stepThresholdPx = with(density) { 64.dp.toPx() }
    var dragAccumulator by remember(task.id) { mutableFloatStateOf(0f) }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptics.tap()
                    onTogglePauseResume()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptics.destructive()
                    onCancel()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    val badgeColor = when (task.status) {
        TaskStatus.DOWNLOADING -> VeloDS.sections.downloads.primary
        TaskStatus.COMPLETED -> VeloDS.states.success
        TaskStatus.PAUSED -> VeloDS.sections.tools.primary
        TaskStatus.FAILED -> colors.danger
        else -> colors.textSecondary
    }
    val badgeBg = when (task.status) {
        TaskStatus.DOWNLOADING -> VeloDS.sections.downloads.soft(colors.isDark)
        TaskStatus.COMPLETED -> VeloDS.sections.accounts.soft(colors.isDark)
        TaskStatus.PAUSED -> VeloDS.sections.tools.soft(colors.isDark)
        TaskStatus.FAILED -> colors.dangerSoft
        else -> colors.surfaceHigh
    }
    val statusText = when (task.status) {
        TaskStatus.DOWNLOADING -> str(R.string.phase_downloading)
        TaskStatus.PAUSED -> str(R.string.phase_paused)
        TaskStatus.FAILED -> str(R.string.phase_failed)
        TaskStatus.COMPLETED -> str(R.string.phase_completed)
        else -> str(R.string.phase_queued)
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.fillMaxWidth(),
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> VeloDS.sections.downloads.soft(colors.isDark)
                SwipeToDismissBoxValue.EndToStart -> colors.dangerSoft
                else -> colors.background
            }
            val align = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                else -> Alignment.Center
            }
            val icon = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (task.status == TaskStatus.DOWNLOADING) VeloIcons.Pause else VeloIcons.Play
                }
                SwipeToDismissBoxValue.EndToStart -> VeloIcons.Delete
                else -> null
            }
            val tint = if (direction == SwipeToDismissBoxValue.EndToStart) colors.danger else VeloDS.sections.downloads.primary
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(VeloRadii.lg))
                    .background(bgColor)
                    .padding(horizontal = VeloSpacing.md),
                contentAlignment = align
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    ) {
        VeloBentoCard(
            tone = VeloCardTone.Default,
            contentPadding = PaddingValues(VeloSpacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = if (dragAccumulator != 0f) (dragAccumulator * 0.2f).coerceIn(-18f, 18f) else 0f
                }
                .testTag("queue_task_card_${task.id}")
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canReorder) {
                    Box(
                        modifier = Modifier
                            .size(width = 28.dp, height = 48.dp)
                            .clip(RoundedCornerShape(VeloRadii.sm))
                            .pointerInput(task.id) {
                                detectVerticalDragGestures(
                                    onDragEnd = { dragAccumulator = 0f },
                                    onDragCancel = { dragAccumulator = 0f },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragAccumulator += dragAmount
                                        if (dragAccumulator >= stepThresholdPx) {
                                            dragAccumulator -= stepThresholdPx
                                            haptics.tick()
                                            onDragReorderStep(1)
                                        } else if (dragAccumulator <= -stepThresholdPx) {
                                            dragAccumulator += stepThresholdPx
                                            haptics.tick()
                                            onDragReorderStep(-1)
                                        }
                                    }
                                )
                            }
                            .testTag("drag_handle_${task.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = VeloIcons.DragHandle,
                            contentDescription = str(R.string.queue_drag_reorder),
                            tint = colors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 46.dp)
                        .clip(RoundedCornerShape(VeloRadii.sm))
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
                            tint = colors.accent
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = task.title,
                        style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = statusText,
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = badgeColor
                            )
                        }

                        val platformName = task.platform.ifBlank { detectPlatform(task.url) }
                        if (platformName.isNotBlank()) {
                            Text(
                                text = platformName,
                                style = VeloDS.type.caption,
                                color = colors.textSecondary
                            )
                        }

                        val formatBadge = when {
                            task.engineKind == EngineKind.DIRECT -> task.targetFormat.uppercase().ifBlank { "FILE" }
                            task.isAudioOnly -> task.targetFormat.uppercase()
                            task.maxHeight > 0 -> "${task.maxHeight}p"
                            else -> "MP4"
                        }
                        Text(
                            text = "• $formatBadge" + if (task.hasClip) " (${formatTime(task.clipStartSec)}-${formatTime(task.clipEndSec)})" else "",
                            style = VeloDS.type.monoTabular,
                            color = colors.textSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (task.isFromPlaylist) {
                        Text(
                            text = task.playlistTitle,
                            style = VeloDS.type.caption,
                            color = colors.textMuted,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val constraintTags = buildList {
                        if (task.isScheduledFuture) add(str(R.string.queue_scheduled_badge))
                        if (task.requireCharging) add(str(R.string.schedule_charging_badge))
                        if (task.speedLimitKbps > 0) add("${task.speedLimitKbps} KB/s")
                        if (task.retryCount > 0) add(str(R.string.queue_retry_badge, task.retryCount))
                    }
                    if (constraintTags.isNotEmpty()) {
                        Text(
                            text = constraintTags.joinToString(" • "),
                            style = VeloDS.type.monoTabular,
                            color = colors.accent,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (task.status == TaskStatus.DOWNLOADING ||
                task.status == TaskStatus.PAUSED ||
                task.statusMessage.isNotBlank()
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                val isProcessingPhase = task.status == TaskStatus.DOWNLOADING &&
                    task.progress >= 0.99f &&
                    (task.statusMessage.contains("المعالجة") ||
                        task.statusMessage.contains("دمج") ||
                        task.statusMessage.contains("الحفظ") ||
                        task.statusMessage.contains("التحقق"))
                val progressValue = when {
                    task.status == TaskStatus.PAUSED -> task.progress.coerceIn(0f, 1f)
                    isProcessingPhase -> null
                    task.status == TaskStatus.DOWNLOADING && task.progress > 0.005f -> task.progress.coerceIn(0f, 1f)
                    task.status == TaskStatus.QUEUED -> task.progress.takeIf { it > 0.005f }
                    else -> null
                }
                val segs = telemetry?.segmentFractions.orEmpty()
                if (task.status == TaskStatus.DOWNLOADING || task.status == TaskStatus.PAUSED || task.downloadedBytes > 0L) {
                    VeloSegmentProgressBar(
                        segmentFractions = segs,
                        fallbackProgress = progressValue,
                        height = 6.dp,
                        color = if (task.status == TaskStatus.PAUSED) colors.warning else colors.accent
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                if (task.statusMessage.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = task.statusMessage,
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Medium),
                            color = if (task.status == TaskStatus.PAUSED) colors.warning else colors.accent,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val conns = telemetry?.activeConnections ?: 0
                        if (conns > 1) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(VeloRadii.pill))
                                    .background(colors.accentSoft)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = str(R.string.queue_connections_fmt, conns),
                                    style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                                    color = colors.accent
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                }
                if (task.totalBytes > 0L || task.downloadedBytes > 0L || task.speedText.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val bytesInfo = when {
                            task.totalBytes > 0L -> "${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}"
                            task.downloadedBytes > 0L -> formatBytes(task.downloadedBytes)
                            else -> str(R.string.notif_preparing)
                        }
                        Text(
                            text = bytesInfo,
                            style = VeloDS.type.monoTabular,
                            color = colors.textSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val speedEta = listOf(task.speedText, task.etaText)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                        if (speedEta.isNotBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = speedEta,
                                style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.accent
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (task.status == TaskStatus.QUEUED) {
                    TactileQueueCircleButton(
                        icon = VeloIcons.Schedule,
                        contentDescription = str(R.string.queue_task_options_title),
                        tint = colors.accent,
                        bg = colors.surfaceLow,
                        lipColor = if (colors.isDark) androidx.compose.ui.graphics.Color(0xFF0F172A) else androidx.compose.ui.graphics.Color(0xFFCBD5E1),
                        borderColor = colors.hairline,
                        onClick = onOpenOptions,
                        testTag = "queue_options_${task.id}"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    TactileQueueCircleButton(
                        icon = VeloIcons.MoveTop,
                        contentDescription = str(R.string.action_move_top),
                        tint = colors.textSecondary,
                        bg = colors.surfaceLow,
                        lipColor = if (colors.isDark) androidx.compose.ui.graphics.Color(0xFF0F172A) else androidx.compose.ui.graphics.Color(0xFFCBD5E1),
                        borderColor = colors.hairline,
                        onClick = onMoveTop,
                        testTag = "move_top_${task.id}"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }

                if (task.status == TaskStatus.FAILED) {
                    val diag = remember(task.errorMessage, task.errorCode) {
                        ErrorDiagnostics.diagnoseDetailed(task.errorMessage, task.errorCode)
                    }
                    val diagHint = when (diag.category) {
                        ErrorCategory.AUTH_COOKIES -> str(R.string.diag_advice_auth_cookies)
                        ErrorCategory.RATE_LIMIT_BOT -> str(R.string.diag_advice_rate_limit)
                        ErrorCategory.NETWORK_TIMEOUT -> str(R.string.diag_advice_network)
                        ErrorCategory.STORAGE_FULL -> str(R.string.diag_advice_storage)
                        ErrorCategory.UNAVAILABLE_PRIVATE -> str(R.string.diag_advice_unavailable)
                        ErrorCategory.FORMAT_UNSUPPORTED -> str(R.string.diag_advice_format)
                        ErrorCategory.GENERIC -> str(R.string.diag_advice_generic)
                    }
                    val recoveryLabel = when (diag.recoveryAction) {
                        RecoveryAction.RELOGIN_BROWSER -> str(R.string.recovery_relogin_browser)
                        RecoveryAction.REFRESH_LINK -> str(R.string.recovery_refresh_link)
                        RecoveryAction.RETRY_LOWER_QUALITY -> str(R.string.recovery_lower_quality)
                        RecoveryAction.OPEN_BROWSER_SNIFFER -> str(R.string.recovery_open_sniffer)
                        RecoveryAction.FREE_STORAGE -> str(R.string.recovery_free_storage)
                        RecoveryAction.RETRY_NOW,
                        RecoveryAction.TRY_DIRECT_ENGINE,
                        RecoveryAction.UPDATE_YTDLP -> str(R.string.recovery_retry_now)
                    }
                    VeloBentoCard(
                        tone = VeloCardTone.Low,
                        neonColor = colors.danger,
                        contentPadding = PaddingValues(VeloSpacing.xs),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("queue_error_diag_${task.id}")
                    ) {
                        Text(
                            text = diagHint,
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.danger
                        )
                        if (task.errorMessage.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = task.errorMessage,
                                style = VeloDS.type.monoTabular,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    VeloButton(
                        text = recoveryLabel,
                        leadingIcon = VeloIcons.Fix,
                        variant = VeloButtonVariant.Primary,
                        accentColor = VeloDS.sections.downloads.primary,
                        onClick = {
                            when (diag.recoveryAction) {
                                RecoveryAction.RELOGIN_BROWSER -> onOpenBrowser(
                                    task.pageSourceUrl.ifBlank { task.url },
                                    task.useAccountDomain.ifBlank { null },
                                    true
                                )
                                RecoveryAction.REFRESH_LINK -> onRefreshLink()
                                RecoveryAction.RETRY_LOWER_QUALITY -> onRetryLowerQuality()
                                RecoveryAction.OPEN_BROWSER_SNIFFER -> onOpenBrowser(
                                    task.pageSourceUrl.ifBlank { task.url },
                                    null,
                                    false
                                )
                                RecoveryAction.FREE_STORAGE -> onOpenStorageSettings()
                                RecoveryAction.RETRY_NOW,
                                RecoveryAction.TRY_DIRECT_ENGINE,
                                RecoveryAction.UPDATE_YTDLP -> onRetryNow()
                            }
                        },
                        modifier = Modifier.testTag("queue_recovery_cta_${task.id}")
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }

                if (task.status != TaskStatus.COMPLETED) {
                VeloButton(
                    text = if (task.status == TaskStatus.DOWNLOADING) str(R.string.action_pause)
                    else str(R.string.action_resume),
                    leadingIcon = if (task.status == TaskStatus.DOWNLOADING) VeloIcons.Pause else VeloIcons.Play,
                    variant = VeloButtonVariant.Secondary,
                    onClick = onTogglePauseResume,
                    modifier = Modifier.testTag(
                        if (task.status == TaskStatus.DOWNLOADING) "pause_task_${task.id}"
                        else "resume_task_${task.id}"
                    )
                )

                Spacer(modifier = Modifier.width(6.dp))
                TactileQueueCircleButton(
                    icon = VeloIcons.Close,
                    contentDescription = str(R.string.action_cancel),
                    tint = colors.danger,
                    bg = colors.dangerSoft,
                    lipColor = colors.danger.copy(alpha = 0.38f),
                    borderColor = colors.danger.copy(alpha = 0.35f),
                    isDestructive = true,
                    onClick = onCancel,
                    testTag = "cancel_task_${task.id}"
                )
                }
            }
        }
    }
}

@Composable
private fun TactileQueueCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
    bg: androidx.compose.ui.graphics.Color,
    lipColor: androidx.compose.ui.graphics.Color,
    borderColor: androidx.compose.ui.graphics.Color,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lip = 2.5.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lip else 0.dp,
        animationSpec = com.mediaarchiver.ui.designsystem.VeloMotion.bouncySpring(reduceMotion),
        label = "queue_circle_y"
    )
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(lipColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = androidx.compose.ui.semantics.Role.Button
            ) {
                if (isDestructive) haptics.destructive() else haptics.tap()
                onClick()
            }
            .padding(bottom = lip)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .offset(y = pressOffsetY)
                .clip(CircleShape)
                .background(bg)
                .border(1.5.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}
