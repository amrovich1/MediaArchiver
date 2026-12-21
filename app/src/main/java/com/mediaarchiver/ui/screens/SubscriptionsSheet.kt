package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.data.db.SubscriptionEntity
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloEmptyState
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.designsystem.VeloToggle
import com.mediaarchiver.ui.theme.str

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubscriptionsSheet(
    visible: Boolean,
    subscriptions: List<SubscriptionEntity>,
    onCreate: (title: String, feedUrl: String, autoDownload: Boolean, maxHeight: Int, keywordFilter: String, audioOnly: Boolean) -> Unit,
    onToggleEnabled: (Long, Boolean) -> Unit,
    onToggleAutoDownload: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onCheckNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    var showAddForm by remember(visible) { mutableStateOf(false) }
    var newUrl by remember(visible) { mutableStateOf("") }
    var newTitle by remember(visible) { mutableStateOf("") }
    var newKeywords by remember(visible) { mutableStateOf("") }
    var newAutoDownload by remember(visible) { mutableStateOf(true) }
    var newAudioOnly by remember(visible) { mutableStateOf(false) }
    var newMaxHeight by remember(visible) { mutableIntStateOf(720) }

    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = VeloIcons.Subscriptions,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = str(R.string.sub_sheet_title),
                    style = VeloDS.type.headline,
                    color = colors.textPrimary
                )
            }
            VeloChip(
                label = if (showAddForm) str(R.string.action_cancel) else str(R.string.sub_add_chip),
                selected = showAddForm,
                leadingIcon = if (showAddForm) VeloIcons.Close else VeloIcons.Add,
                onClick = { showAddForm = !showAddForm },
                modifier = Modifier.testTag("sub_toggle_add_form")
            )
        }

        if (showAddForm) {
            VeloBentoCard(
                tone = VeloCardTone.Low,
                contentPadding = PaddingValues(VeloSpacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                VeloTextField(
                    value = newUrl,
                    onValueChange = { newUrl = it },
                    label = str(R.string.sub_url_label),
                    placeholder = if (com.mediaarchiver.BuildConfig.IS_PLAY_EDITION) "https://feeds.simplecast.com/..." else "https://youtube.com/@channel/videos",
                    leadingIcon = VeloIcons.Link,
                    modifier = Modifier.fillMaxWidth()
                )
                VeloTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = str(R.string.sub_name_label),
                    placeholder = str(R.string.sub_name_hint),
                    modifier = Modifier.fillMaxWidth()
                )
                VeloTextField(
                    value = newKeywords,
                    onValueChange = { newKeywords = it },
                    label = str(R.string.sub_keyword_label),
                    placeholder = str(R.string.sub_keyword_hint),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!newAudioOnly) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        listOf(480, 720, 1080).forEach { h ->
                            VeloChip(
                                label = "${h}p",
                                selected = newMaxHeight == h,
                                numeric = true,
                                onClick = { newMaxHeight = h }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(str(R.string.sub_auto_download), style = VeloDS.type.body, color = colors.textPrimary)
                    VeloToggle(
                        checked = newAutoDownload,
                        onCheckedChange = { newAutoDownload = it },
                        contentDesc = str(R.string.sub_auto_download)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(str(R.string.sub_audio_only), style = VeloDS.type.body, color = colors.textPrimary)
                    VeloToggle(
                        checked = newAudioOnly,
                        onCheckedChange = { newAudioOnly = it },
                        contentDesc = str(R.string.sub_audio_only)
                    )
                }
                VeloButton(
                    text = str(R.string.sub_subscribe_btn),
                    leadingIcon = VeloIcons.Check,
                    variant = VeloButtonVariant.Primary,
                    accentColor = VeloDS.sections.library.primary,
                    enabled = newUrl.isNotBlank(),
                    fillWidth = true,
                    onClick = {
                        onCreate(newTitle, newUrl, newAutoDownload, newMaxHeight, newKeywords, newAudioOnly)
                        newUrl = ""
                        newTitle = ""
                        newKeywords = ""
                        showAddForm = false
                    },
                    modifier = Modifier.testTag("sub_create_submit")
                )
            }
        }

        if (subscriptions.isEmpty()) {
            VeloEmptyState(
                icon = VeloIcons.Subscriptions,
                title = str(R.string.sub_empty_title),
                subtitle = str(R.string.sub_empty_subtitle),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                items(subscriptions, key = { it.id }) { sub ->
                    VeloBentoCard(
                        tone = VeloCardTone.Low,
                        contentPadding = PaddingValues(VeloSpacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subscription_card_${sub.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sub.title,
                                    style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = listOfNotNull(
                                    sub.platform.takeIf { it.isNotBlank() },
                                    if (sub.audioOnly) str(R.string.mode_audio) else "${sub.maxHeight}p",
                                    sub.keywordFilter.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = VeloDS.type.caption,
                                        color = colors.textSecondary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VeloToggle(
                                    checked = sub.enabled,
                                    onCheckedChange = { onToggleEnabled(sub.id, it) },
                                    contentDesc = sub.title
                                )
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                            indication = null,
                                            role = androidx.compose.ui.semantics.Role.Button
                                        ) { onDelete(sub.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 36.dp, height = 38.dp)
                                            .clip(CircleShape)
                                            .background(com.mediaarchiver.ui.designsystem.veloLipColor(colors.danger, colors.isDark).copy(alpha = 0.45f))
                                            .padding(bottom = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape)
                                                .background(colors.dangerSoft),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = VeloIcons.Delete,
                                                contentDescription = str(R.string.action_remove),
                                                tint = colors.danger,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VeloChip(
                                label = if (sub.autoDownload) str(R.string.sub_mode_auto) else str(R.string.sub_mode_notify),
                                selected = sub.autoDownload,
                                onClick = { onToggleAutoDownload(sub.id, !sub.autoDownload) }
                            )
                        }
                    }
                }
            }
        }

        if (subscriptions.isNotEmpty()) {
            VeloButton(
                text = str(R.string.sub_check_now),
                leadingIcon = VeloIcons.Refresh,
                variant = VeloButtonVariant.Secondary,
                fillWidth = true,
                onClick = onCheckNow,
                modifier = Modifier.testTag("sub_check_now_button")
            )
        }
    }
}
