package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediaarchiver.R
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.ui.designsystem.VeloAssetSlots
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloCelebrationBurst
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.designsystem.VeloEmptyState
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSectionIconBadge
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.QueueViewModel

@Composable
fun QueueScreen(
    viewModel: QueueViewModel,
    onOpenBrowser: (url: String, domain: String?, isLoginFocus: Boolean) -> Unit = { _, _, _ -> },
    onOpenStorageSettings: () -> Unit = {},
    onOpenHome: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tasks by viewModel.queueTasks.collectAsStateWithLifecycle()
    val waitingForWifi by viewModel.waitingForWifi.collectAsStateWithLifecycle()
    val waitingForCharging by viewModel.waitingForCharging.collectAsStateWithLifecycle()
    val waitingForInternet by viewModel.waitingForInternet.collectAsStateWithLifecycle()
    val pendingCancel by viewModel.taskPendingCancel.collectAsStateWithLifecycle()
    val showClearAllConfirm by viewModel.showClearAllConfirm.collectAsStateWithLifecycle()
    val telemetryMap by viewModel.taskTelemetry.collectAsStateWithLifecycle()
    val colors = VeloDS.colors
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val downloadsPalette = VeloDS.sections.downloads
    val haptics = rememberVeloHaptics()
    var taskForOptions by remember { mutableStateOf<DownloadTaskEntity?>(null) }
    var filter by remember { mutableStateOf(0) }
    var celebrationTrigger by remember { mutableIntStateOf(0) }
    var prevStatuses by remember { mutableStateOf<Map<Long, TaskStatus>?>(null) }

    // Trigger a single joyful celebration burst when any active/queued task finishes
    LaunchedEffect(tasks) {
        val currentMap = tasks.associate { it.id to it.status }
        val previous = prevStatuses
        if (previous != null) {
            val newlyCompleted = tasks.any { task ->
                task.status == TaskStatus.COMPLETED &&
                    previous[task.id] != null &&
                    previous[task.id] != TaskStatus.COMPLETED
            }
            if (newlyCompleted) {
                haptics.confirm()
                celebrationTrigger += 1
            }
        }
        prevStatuses = currentMap
    }

    val visibleTasks = when (filter) { 1 -> tasks.filter { it.status == TaskStatus.DOWNLOADING || it.status == TaskStatus.QUEUED || it.status == TaskStatus.PAUSED }; 2 -> tasks.filter { it.status == TaskStatus.COMPLETED }; 3 -> tasks.filter { it.status == TaskStatus.FAILED }; else -> tasks }

    val downloadingCount = tasks.count { it.status == TaskStatus.DOWNLOADING }
    val queuedCount = tasks.count { it.status == TaskStatus.QUEUED }
    val pausedCount = tasks.count { it.status == TaskStatus.PAUSED }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VeloSectionIconBadge(
                    icon = VeloIcons.Queue,
                    color = downloadsPalette.primary,
                    size = 42.dp,
                    iconSize = 22.dp,
                    idlePhaseSeed = "queue_hdr"
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(text = str(R.string.nav_queue), style = VeloDS.type.display.copy(lineHeight = 1.4.em), color = colors.textPrimary, maxLines = 2)
                    Text(text = if (isArabic) "تابع كل تحميل خطوة بخطوة" else "Follow every download step by step", style = VeloDS.type.caption, color = colors.textSecondary, maxLines = 2)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)) {
                listOf("الكل" to "All", "جاري" to "Active", "مكتمل" to "Done", "فشل" to "Failed").forEachIndexed { i, label ->
                    VeloChip(label = if (isArabic) label.first else label.second, selected = filter == i, accentColor = downloadsPalette.primary, onClick = { filter = i })
                }
            }
            if (tasks.isNotEmpty()) {
                QueueControlStrip(
                    downloadingCount = downloadingCount,
                    queuedCount = queuedCount,
                    pausedCount = pausedCount,
                    onPauseAll = viewModel::pauseAll,
                    onResumeAll = viewModel::resumeAll,
                    onDeleteAll = viewModel::requestCancelAll
                )
            }

            if (waitingForInternet) {
                VeloBentoCard(
                    tone = VeloCardTone.Elevated,
                    neonColor = colors.danger,
                    contentPadding = PaddingValues(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("queue_internet_waiting_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = VeloIcons.WifiOff,
                            contentDescription = null,
                            tint = colors.danger
                        )
                        Text(
                            text = str(R.string.queue_network_waiting),
                            style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                            color = colors.danger
                        )
                    }
                }
            }

            if (waitingForWifi) {
                VeloBentoCard(
                    tone = VeloCardTone.Elevated,
                    neonColor = colors.warning,
                    contentPadding = PaddingValues(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = VeloIcons.WifiOff,
                            contentDescription = null,
                            tint = colors.warning
                        )
                        Text(
                            text = str(R.string.queue_wifi_waiting),
                            style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                            color = colors.warning
                        )
                    }
                }
            }

            if (waitingForCharging) {
                VeloBentoCard(
                    tone = VeloCardTone.Elevated,
                    neonColor = colors.accent,
                    contentPadding = PaddingValues(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = VeloIcons.Charging,
                            contentDescription = null,
                            tint = colors.accent
                        )
                        Text(
                            text = str(R.string.queue_charging_waiting),
                            style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                            color = colors.accent
                        )
                    }
                }
            }

            if (visibleTasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.md)
                    ) {
                        VeloAssetSlots.EmptyDownloads(
                            size = 64.dp,
                            tint = downloadsPalette.primary
                        )
                        VeloEmptyState(
                            icon = VeloIcons.Capture,
                            title = when (filter) {
                                1 -> if (isArabic) "لا توجد تحميلات جارية" else "No active downloads"
                                2 -> if (isArabic) "لا توجد تحميلات مكتملة بعد" else "No completed downloads yet"
                                3 -> if (isArabic) "لا توجد تحميلات فاشلة" else "No failed downloads"
                                else -> str(R.string.queue_empty_title)
                            },
                            subtitle = null
                        )
                        VeloButton(
                            text = if (filter != 0) {
                                if (isArabic) "عرض الكل" else "Show all"
                            } else if (isArabic) "الصق رابطاً للتحميل" else "Paste a link to download",
                            leadingIcon = VeloIcons.Capture,
                            accentColor = downloadsPalette.primary,
                            onClick = { if (filter != 0) filter = 0 else onOpenHome() },
                            modifier = Modifier.testTag("queue_empty_paste_cta")
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm),
                    contentPadding = PaddingValues(bottom = VeloSpacing.lg)
                ) {
                    items(visibleTasks, key = { it.id }) { task ->
                        QueueTaskBentoCard(
                            task = task,
                            telemetry = telemetryMap[task.id],
                            canReorder = task.status == TaskStatus.QUEUED && queuedCount > 1,
                            onTogglePauseResume = { viewModel.togglePauseResume(task) },
                            onMoveTop = { viewModel.moveToTop(task.id) },
                            onDragReorderStep = { delta -> viewModel.moveQueuedItem(task.id, delta) },
                            onOpenOptions = { taskForOptions = task },
                            onRefreshLink = { viewModel.refreshExpiredLink(task.id) },
                            onRetryNow = { viewModel.retryTask(task.id) },
                            onRetryLowerQuality = { viewModel.retryTaskWithLowerQuality(task.id) },
                            onOpenBrowser = onOpenBrowser,
                            onOpenStorageSettings = onOpenStorageSettings,
                            onCancel = { viewModel.requestCancel(task) }
                        )
                    }
                }
            }
        }

        // Non-blocking celebration overlay when a download completes
        VeloCelebrationBurst(
            triggerKey = celebrationTrigger,
            accentColor = downloadsPalette.primary,
            onFinished = { celebrationTrigger = 0 }
        )
    }

    QueueScheduleSheet(
        task = taskForOptions,
        onSave = { taskId, delayMins, reqCharging, speedLimit ->
            viewModel.updateTaskSchedule(taskId, delayMins, reqCharging)
            viewModel.updateTaskSpeedLimit(taskId, speedLimit)
        },
        onDismiss = { taskForOptions = null }
    )

    VeloDialog(
        visible = showClearAllConfirm,
        onDismiss = viewModel::dismissCancelAll,
        title = str(R.string.queue_delete_all_title),
        confirmLabel = str(R.string.queue_delete_all_confirm),
        onConfirm = viewModel::confirmCancelAll,
        dismissLabel = str(R.string.action_cancel),
        destructive = true
    ) {
        Text(
            text = str(R.string.queue_delete_all_body, tasks.size),
            style = VeloDS.type.body,
            color = colors.textSecondary
        )
    }

    VeloBottomSheet(
        visible = pendingCancel != null,
        onDismiss = viewModel::dismissCancel
    ) {
        val target = pendingCancel
        if (target != null) {
            Text(
                text = str(R.string.cancel_sheet_title),
                style = VeloDS.type.headline,
                color = colors.textPrimary
            )
            Text(
                text = target.title,
                style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = str(R.string.cancel_sheet_body),
                style = VeloDS.type.body,
                color = colors.textSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                VeloButton(
                    text = str(R.string.cancel_sheet_keep),
                    onClick = viewModel::dismissCancel,
                    variant = VeloButtonVariant.Secondary,
                    modifier = Modifier.weight(1f)
                )
                VeloButton(
                    text = str(R.string.cancel_sheet_confirm),
                    onClick = viewModel::confirmCancel,
                    variant = VeloButtonVariant.Destructive,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_cancel_task_button")
                )
            }
        }
    }
}
