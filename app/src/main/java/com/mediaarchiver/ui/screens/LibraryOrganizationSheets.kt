package com.mediaarchiver.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.data.db.CollectionEntity
import com.mediaarchiver.data.db.TagEntity
import com.mediaarchiver.domain.VaultHealthReport
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloCircularProgress
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.str

internal val VeloSwatchColors = listOf(
    0xFF2DD4BF, // Soft Teal
    0xFF38BDF8, // Calm Sky
    0xFFFBBF24, // Warm Amber
    0xFFFB7185, // Soft Rose
    0xFFA78BFA, // Lavender
    0xFF4ADE80  // Mint Sage
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryManageOrgSheet(
    visible: Boolean,
    collections: List<CollectionEntity>,
    tags: List<TagEntity>,
    onCreateCollection: (String, Long) -> Unit,
    onDeleteCollection: (Long) -> Unit,
    onCreateTag: (String, Long) -> Unit,
    onDeleteTag: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    var colName by remember { mutableStateOf("") }
    var colColor by remember { mutableLongStateOf(VeloSwatchColors.first()) }
    var tagName by remember { mutableStateOf("") }
    var tagColor by remember { mutableLongStateOf(VeloSwatchColors[1]) }

    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.md)
        ) {
            Text(
                text = str(R.string.org_manage_title),
                style = VeloDS.type.headline,
                color = colors.textPrimary
            )

            // Collections section
            VeloBentoCard(tone = VeloCardTone.Low, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = str(R.string.org_collections_title),
                    style = VeloDS.type.title,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VeloTextField(
                        value = colName,
                        onValueChange = { colName = it },
                        placeholder = str(R.string.org_collection_hint),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("org_collection_input")
                    )
                    VeloButton(
                        text = str(R.string.org_add),
                        leadingIcon = VeloIcons.Add,
                        enabled = colName.isNotBlank(),
                        onClick = {
                            onCreateCollection(colName, colColor)
                            colName = ""
                        },
                        modifier = Modifier.testTag("org_collection_add_btn")
                    )
                }
                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                SwatchPickerRow(selectedHex = colColor, onSelect = { colColor = it })
                if (collections.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(VeloSpacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        collections.forEach { col ->
                            RemovableOrgPill(
                                label = col.name,
                                colorHex = col.colorHex,
                                onDelete = { onDeleteCollection(col.id) }
                            )
                        }
                    }
                }
            }

            // Colored Tags section
            VeloBentoCard(tone = VeloCardTone.Low, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = str(R.string.org_tags_title),
                    style = VeloDS.type.title,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VeloTextField(
                        value = tagName,
                        onValueChange = { tagName = it },
                        placeholder = str(R.string.org_tag_hint),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("org_tag_input")
                    )
                    VeloButton(
                        text = str(R.string.org_add),
                        leadingIcon = VeloIcons.Add,
                        enabled = tagName.isNotBlank(),
                        onClick = {
                            onCreateTag(tagName, tagColor)
                            tagName = ""
                        },
                        modifier = Modifier.testTag("org_tag_add_btn")
                    )
                }
                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                SwatchPickerRow(selectedHex = tagColor, onSelect = { tagColor = it })
                if (tags.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(VeloSpacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        tags.forEach { tag ->
                            RemovableOrgPill(
                                label = tag.name,
                                colorHex = tag.colorHex,
                                onDelete = { onDeleteTag(tag.id) }
                            )
                        }
                    }
                }
            }

            VeloButton(
                text = str(R.string.action_done),
                variant = VeloButtonVariant.Primary,
                fillWidth = true,
                onClick = onDismiss
            )
        }
    }
}

@Composable
private fun SwatchPickerRow(selectedHex: Long, onSelect: (Long) -> Unit) {
    val colors = VeloDS.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VeloSwatchColors.forEach { hex ->
            val selected = hex == selectedHex
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .then(
                        if (selected) Modifier.border(2.dp, colors.textPrimary, CircleShape)
                        else Modifier
                    )
                    .clickable { onSelect(hex) },
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = VeloIcons.Check,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RemovableOrgPill(
    label: String,
    colorHex: Long,
    onDelete: () -> Unit
) {
    val colors = VeloDS.colors
    val dotColor = Color(colorHex)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(VeloRadii.pill))
            .background(colors.surfaceHigh)
            .border(0.75.dp, dotColor.copy(alpha = 0.55f), RoundedCornerShape(VeloRadii.pill))
            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(24.dp)
        ) {
            Icon(
                imageVector = VeloIcons.Close,
                contentDescription = str(R.string.action_remove),
                tint = colors.textSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
internal fun SaveSmartSearchDialog(
    visible: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(visible) { mutableStateOf("") }
    VeloDialog(
        visible = visible,
        onDismiss = onDismiss,
        title = str(R.string.smart_search_save_title),
        confirmLabel = str(R.string.smart_search_save_btn),
        dismissLabel = str(R.string.action_cancel),
        onConfirm = {
            if (name.isNotBlank()) {
                onSave(name)
                onDismiss()
            }
        }
    ) {
        VeloTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = str(R.string.smart_search_name_hint),
            modifier = Modifier.testTag("smart_search_name_input")
        )
    }
}

@Composable
internal fun VaultStorageStatsSheet(
    visible: Boolean,
    report: VaultHealthReport,
    isScanning: Boolean,
    onRefresh: () -> Unit,
    onCleanMissing: () -> Unit,
    onCleanDuplicates: () -> Unit,
    onClearTempCache: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = str(R.string.stats_title),
                    style = VeloDS.type.headline,
                    color = colors.textPrimary
                )
                if (isScanning) {
                    VeloCircularProgress(size = 20.dp)
                } else {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = VeloIcons.Refresh,
                            contentDescription = str(R.string.action_retry),
                            tint = colors.accent
                        )
                    }
                }
            }

            // Summary Bento Card + Video vs Audio Canvas stacked chart
            VeloBentoCard(tone = VeloCardTone.Elevated, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = str(R.string.stats_total_vault),
                            style = VeloDS.type.caption,
                            color = colors.textSecondary
                        )
                        Text(
                            text = formatBytes(report.totalVaultBytes),
                            style = VeloDS.type.display,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = str(R.string.stats_items_count, report.totalCompletedCount),
                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.accent
                    )
                }

                Spacer(modifier = Modifier.height(VeloSpacing.sm))

                val totalNonZero = (report.videoBytes + report.audioBytes).coerceAtLeast(1L).toFloat()
                val videoFrac = (report.videoBytes / totalNonZero).coerceIn(0f, 1f)
                val videoColor = colors.accent
                val audioColor = Color(0xFF38BDF8)
                val trackColor = colors.surfaceHighest

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    drawRoundRect(
                        color = trackColor,
                        size = size,
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                    if (report.videoBytes + report.audioBytes > 0L) {
                        val vw = size.width * videoFrac
                        if (vw > 0f) {
                            drawRoundRect(
                                color = videoColor,
                                size = Size(vw, size.height),
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                            )
                        }
                        val aw = size.width - vw
                        if (aw > 0f) {
                            drawRoundRect(
                                color = audioColor,
                                topLeft = Offset(vw, 0f),
                                size = Size(aw, size.height),
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${str(R.string.mode_video)}: ${formatBytes(report.videoBytes)}",
                        style = VeloDS.type.monoTabular,
                        color = colors.accent
                    )
                    Text(
                        text = "${str(R.string.mode_audio)}: ${formatBytes(report.audioBytes)}",
                        style = VeloDS.type.monoTabular,
                        color = audioColor
                    )
                }
            }

            // Platform Storage Breakdown Bar Chart
            if (report.platformStats.isNotEmpty()) {
                VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = str(R.string.stats_by_platform),
                        style = VeloDS.type.title,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(VeloSpacing.sm))
                    report.platformStats.forEachIndexed { idx, bucket ->
                        val barColor = Color(VeloSwatchColors[idx % VeloSwatchColors.size])
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${bucket.label} (${bucket.itemCount})",
                                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = formatBytes(bucket.bytes),
                                    style = VeloDS.type.monoTabular,
                                    color = colors.textSecondary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(VeloRadii.pill))
                                    .background(colors.surfaceHigh)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(bucket.fraction.coerceAtLeast(0.04f))
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(VeloRadii.pill))
                                        .background(barColor)
                                )
                            }
                        }
                    }
                }
            }

            // Smart Vault Health & Cleanup
            VeloBentoCard(tone = VeloCardTone.Low, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = str(R.string.stats_health_title),
                    style = VeloDS.type.title,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(VeloSpacing.xs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = str(R.string.stats_missing_files, report.missingFileItems.size),
                        style = VeloDS.type.body,
                        color = if (report.missingFileItems.isNotEmpty()) colors.warning else colors.textSecondary
                    )
                    if (report.missingFileItems.isNotEmpty()) {
                        VeloButton(
                            text = str(R.string.stats_clean_action),
                            variant = VeloButtonVariant.Secondary,
                            onClick = onCleanMissing,
                            modifier = Modifier.testTag("stats_clean_missing_btn")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(VeloSpacing.xs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = str(R.string.stats_duplicates, report.duplicateItems.size),
                        style = VeloDS.type.body,
                        color = if (report.duplicateItems.isNotEmpty()) colors.warning else colors.textSecondary
                    )
                    if (report.duplicateItems.isNotEmpty()) {
                        VeloButton(
                            text = str(R.string.stats_clean_action),
                            variant = VeloButtonVariant.Secondary,
                            onClick = onCleanDuplicates,
                            modifier = Modifier.testTag("stats_clean_duplicates_btn")
                        )
                    }
                }

                if (report.tempCacheBytes > 0L) {
                    Spacer(modifier = Modifier.height(VeloSpacing.xs))
                    VeloButton(
                        text = "${str(R.string.settings_clear_cache)} (${formatBytes(report.tempCacheBytes)})",
                        leadingIcon = VeloIcons.Clean,
                        variant = VeloButtonVariant.Ghost,
                        fillWidth = true,
                        onClick = onClearTempCache
                    )
                }
            }

            VeloButton(
                text = str(R.string.action_done),
                variant = VeloButtonVariant.Primary,
                fillWidth = true,
                onClick = onDismiss
            )
        }
    }
}
