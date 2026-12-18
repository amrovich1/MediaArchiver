package com.mediaarchiver.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.mediaarchiver.R
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloToggle
import com.mediaarchiver.ui.theme.str

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QueueScheduleSheet(
    task: DownloadTaskEntity?,
    onSave: (taskId: Long, delayMinutes: Int, requireCharging: Boolean, speedLimitKbps: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    var delayMinutes by remember(task?.id) {
        val remainingMin = if (task != null && task.scheduledAtMs > System.currentTimeMillis()) {
            ((task.scheduledAtMs - System.currentTimeMillis()) / 60_000L).toInt().coerceAtLeast(1)
        } else 0
        mutableIntStateOf(
            when {
                remainingMin <= 0 -> 0
                remainingMin <= 20 -> 15
                remainingMin <= 90 -> 60
                else -> 180
            }
        )
    }
    var requireCharging by remember(task?.id) { mutableStateOf(task?.requireCharging ?: false) }
    var speedLimitKbps by remember(task?.id) { mutableIntStateOf(task?.speedLimitKbps ?: 0) }

    VeloBottomSheet(visible = task != null, onDismiss = onDismiss) {
        if (task != null) {
            Text(
                text = str(R.string.queue_task_options_title),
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
                    text = task.title,
                    style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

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
                            selected = delayMinutes == mins,
                            onClick = { delayMinutes = mins }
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
                        onCheckedChange = { requireCharging = it },
                        contentDesc = str(R.string.schedule_charging_only)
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
                            selected = speedLimitKbps == kbps,
                            numeric = kbps > 0,
                            onClick = { speedLimitKbps = kbps }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            VeloButton(
                text = str(R.string.action_done),
                leadingIcon = VeloIcons.Check,
                variant = VeloButtonVariant.Primary,
                accentColor = VeloDS.sections.downloads.primary,
                fillWidth = true,
                onClick = {
                    onSave(task.id, delayMinutes, requireCharging, speedLimitKbps)
                    onDismiss()
                },
                modifier = Modifier.testTag("queue_schedule_save_button")
            )
        }
    }
}
