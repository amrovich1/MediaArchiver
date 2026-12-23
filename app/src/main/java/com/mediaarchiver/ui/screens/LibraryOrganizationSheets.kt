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
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.mediaarchiver.R
import com.mediaarchiver.data.db.CollectionEntity
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.TagEntity
import com.mediaarchiver.domain.BulkRenameRule
import com.mediaarchiver.domain.RenamePreviewItem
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioIconBadge(
                    icon = VeloIcons.Label,
                    color = VeloDS.sections.library.primary,
                    size = 40.dp,
                    iconSize = 20.dp,
                    idlePhaseSeed = "org_manage_hdr"
                )
                Text(
                    text = str(R.string.org_manage_title),
                    style = VeloDS.type.headline.copy(lineHeight = 1.45.em),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                StudioIconButton(
                    icon = VeloIcons.Close,
                    contentDescription = str(R.string.action_close),
                    onClick = onDismiss
                )
            }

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
                accentColor = VeloDS.sections.library.primary,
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
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        role = androidx.compose.ui.semantics.Role.RadioButton
                    ) { onSelect(hex) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .then(
                            if (selected) Modifier.border(2.5.dp, colors.textPrimary, CircleShape)
                            else Modifier
                        ),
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
            maxLines = 3,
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
    duplicateGroups: List<List<DownloadTaskEntity>> = emptyList(),
    onCleanDuplicateGroup: (List<DownloadTaskEntity>) -> Unit = {},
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StudioIconBadge(
                        icon = VeloIcons.BarChart,
                        color = VeloDS.sections.browser.primary,
                        size = 40.dp,
                        iconSize = 20.dp,
                        idlePhaseSeed = "storage_stats_hdr"
                    )
                    Text(
                        text = str(R.string.stats_title),
                        style = VeloDS.type.headline.copy(lineHeight = 1.45.em),
                        color = colors.textPrimary
                    )
                }
                if (isScanning) {
                    VeloCircularProgress(size = 20.dp)
                } else {
                    StudioIconButton(
                        icon = VeloIcons.Refresh,
                        contentDescription = str(R.string.action_retry),
                        accentColor = VeloDS.sections.browser.primary,
                        onClick = onRefresh
                    )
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
                val audioColor = VeloDS.sections.browser.primary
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

            if (duplicateGroups.isNotEmpty()) {
                VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = str(R.string.duplicate_groups_title),
                        style = VeloDS.type.title,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(VeloSpacing.xs))
                    duplicateGroups.take(6).forEach { group ->
                        val head = group.firstOrNull()
                        if (head != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = head.title,
                                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = str(
                                            R.string.duplicate_group_meta_fmt,
                                            group.size,
                                            formatBytes(head.fileSizeBytes)
                                        ),
                                        style = VeloDS.type.monoTabular,
                                        color = colors.textSecondary
                                    )
                                }
                                VeloButton(
                                    text = str(R.string.stats_clean_action),
                                    variant = VeloButtonVariant.Secondary,
                                    onClick = { onCleanDuplicateGroup(group) },
                                    modifier = Modifier.testTag("clean_dup_group_${head.id}")
                                )
                            }
                        }
                    }
                }
            }

            VeloButton(
                text = str(R.string.action_done),
                variant = VeloButtonVariant.Primary,
                accentColor = VeloDS.sections.library.primary,
                fillWidth = true,
                onClick = onDismiss
            )
        }
    }
}

@Composable
internal fun TrashBinSheet(
    visible: Boolean,
    tasks: List<DownloadTaskEntity>,
    retentionDays: Int,
    onRestore: (DownloadTaskEntity) -> Unit,
    onDeletePermanently: (DownloadTaskEntity) -> Unit,
    onEmptyTrash: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val now = remember(visible, tasks.size) { System.currentTimeMillis() }
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    var purgeTask by remember { mutableStateOf<DownloadTaskEntity?>(null) }

    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StudioIconBadge(
                        icon = VeloIcons.Restore,
                        color = colors.warning,
                        size = 40.dp,
                        iconSize = 20.dp,
                        idlePhaseSeed = "trash_bin_hdr"
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = str(R.string.trash_bin_title),
                                style = VeloDS.type.headline.copy(lineHeight = 1.45.em),
                                color = colors.textPrimary
                            )
                            if (tasks.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(VeloRadii.pill))
                                        .background(colors.warning.copy(alpha = 0.18f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = tasks.size.toString(),
                                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                                        color = colors.warning
                                    )
                                }
                            }
                        }
                        Text(
                            text = str(R.string.trash_bin_subtitle, retentionDays),
                            style = VeloDS.type.caption,
                            color = colors.textSecondary
                        )
                    }
                }
                if (tasks.isNotEmpty()) {
                    VeloButton(
                        text = str(R.string.trash_empty_action),
                        leadingIcon = VeloIcons.DeleteSweep,
                        variant = VeloButtonVariant.Destructive,
                        compact = true,
                        onClick = { confirmEmptyTrash = true },
                        modifier = Modifier.testTag("trash_empty_button")
                    )
                }
            }

            if (tasks.isEmpty()) {
                Text(
                    text = str(R.string.trash_empty_state),
                    style = VeloDS.type.body,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = VeloSpacing.md)
                )
            } else {
                tasks.forEach { task ->
                    val elapsedDays = ((now - task.deletedAtMs).coerceAtLeast(0L) / 86_400_000L).toInt()
                    val daysLeft = (retentionDays - elapsedDays).coerceAtLeast(0)
                    VeloBentoCard(
                        tone = VeloCardTone.Low,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("trash_item_${task.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = task.title,
                                    style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(str(R.string.trash_days_remaining_fmt, daysLeft))
                                        if (task.fileSizeBytes > 0L) {
                                            append(" • ")
                                            append(formatBytes(task.fileSizeBytes))
                                        }
                                    },
                                    style = VeloDS.type.monoTabular,
                                    color = colors.textSecondary
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                StudioIconButton(
                                    icon = VeloIcons.Restore,
                                    contentDescription = str(R.string.trash_restore_action),
                                    accentColor = VeloDS.sections.library.primary,
                                    onClick = { onRestore(task) },
                                    modifier = Modifier.testTag("trash_restore_${task.id}")
                                )
                                StudioIconButton(
                                    icon = VeloIcons.Delete,
                                    contentDescription = str(R.string.trash_delete_forever),
                                    accentColor = colors.danger,
                                    onClick = { purgeTask = task },
                                    modifier = Modifier.testTag("trash_purge_${task.id}")
                                )
                            }
                        }
                    }
                }
            }

            VeloButton(
                text = str(R.string.action_close),
                variant = VeloButtonVariant.Primary,
                accentColor = VeloDS.sections.library.primary,
                fillWidth = true,
                onClick = onDismiss
            )
        }
    }
    VeloDialog(
        visible = confirmEmptyTrash,
        onDismiss = { confirmEmptyTrash = false },
        title = str(R.string.trash_empty_action),
        confirmLabel = str(R.string.trash_empty_action),
        dismissLabel = str(R.string.action_cancel),
        destructive = true,
        onConfirm = {
            confirmEmptyTrash = false
            onEmptyTrash()
        }
    ) {
        Text(
            text = str(R.string.trash_delete_forever),
            style = VeloDS.type.body,
            color = colors.textSecondary
        )
    }
    VeloDialog(
        visible = purgeTask != null,
        onDismiss = { purgeTask = null },
        title = str(R.string.trash_delete_forever),
        confirmLabel = str(R.string.trash_delete_forever),
        dismissLabel = str(R.string.action_cancel),
        destructive = true,
        onConfirm = {
            purgeTask?.let { onDeletePermanently(it) }
            purgeTask = null
        }
    ) {
        Text(
            text = purgeTask?.title.orEmpty(),
            style = VeloDS.type.body,
            color = colors.textSecondary
        )
    }
}

@Composable
internal fun RenameTaskDialog(
    visible: Boolean,
    initialTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    var draft by remember(visible, initialTitle) {
        mutableStateOf(initialTitle.substringBeforeLast('.').ifBlank { initialTitle })
    }
    VeloDialog(
        visible = visible,
        onDismiss = onDismiss,
        title = str(R.string.rename_file_title),
        confirmLabel = str(R.string.rename_confirm_action),
        dismissLabel = str(R.string.action_cancel),
        onConfirm = {
            if (draft.isNotBlank()) {
                onConfirm(draft.trim())
                onDismiss()
            }
        }
    ) {
        Text(
            text = str(R.string.rename_file_hint),
            style = VeloDS.type.caption,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloTextField(
            value = draft,
            onValueChange = { draft = it },
            placeholder = str(R.string.share_overlay_filename_hint),
            leadingIcon = VeloIcons.Rename,
            modifier = Modifier.testTag("rename_single_input")
        )
    }
}

private enum class BulkRenameMode {
    FIND_REPLACE,
    PREFIX,
    SUFFIX,
    SEQUENTIAL
}

@Composable
internal fun BulkRenameSheet(
    visible: Boolean,
    tasks: List<DownloadTaskEntity>,
    onPreview: (BulkRenameRule) -> List<RenamePreviewItem>,
    onApply: (BulkRenameRule) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    var mode by remember(visible) { mutableStateOf(BulkRenameMode.PREFIX) }
    var findText by remember(visible) { mutableStateOf("") }
    var replaceText by remember(visible) { mutableStateOf("") }
    var prefixText by remember(visible) { mutableStateOf("") }
    var suffixText by remember(visible) { mutableStateOf("") }
    var seqBase by remember(visible) { mutableStateOf("Velo") }
    var seqStartText by remember(visible) { mutableStateOf("1") }

    val activeRule = when (mode) {
        BulkRenameMode.FIND_REPLACE -> BulkRenameRule.FindReplace(findText, replaceText)
        BulkRenameMode.PREFIX -> BulkRenameRule.AddPrefix(prefixText)
        BulkRenameMode.SUFFIX -> BulkRenameRule.AddSuffix(suffixText)
        BulkRenameMode.SEQUENTIAL -> BulkRenameRule.Sequential(seqBase, seqStartText.toIntOrNull() ?: 1)
    }
    val previews = remember(visible, tasks, activeRule) {
        if (visible) onPreview(activeRule) else emptyList()
    }

    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Text(
                text = str(R.string.bulk_rename_title, tasks.size),
                style = VeloDS.type.headline,
                color = colors.textPrimary
            )

            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                VeloChip(
                    label = str(R.string.bulk_rename_mode_prefix),
                    selected = mode == BulkRenameMode.PREFIX,
                    onClick = { mode = BulkRenameMode.PREFIX }
                )
                VeloChip(
                    label = str(R.string.bulk_rename_mode_suffix),
                    selected = mode == BulkRenameMode.SUFFIX,
                    onClick = { mode = BulkRenameMode.SUFFIX }
                )
                VeloChip(
                    label = str(R.string.bulk_rename_mode_find_replace),
                    selected = mode == BulkRenameMode.FIND_REPLACE,
                    onClick = { mode = BulkRenameMode.FIND_REPLACE }
                )
                VeloChip(
                    label = str(R.string.bulk_rename_mode_sequential),
                    selected = mode == BulkRenameMode.SEQUENTIAL,
                    onClick = { mode = BulkRenameMode.SEQUENTIAL }
                )
            }

            when (mode) {
                BulkRenameMode.FIND_REPLACE -> {
                    VeloTextField(
                        value = findText,
                        onValueChange = { findText = it },
                        placeholder = str(R.string.bulk_rename_find_hint),
                        modifier = Modifier.testTag("bulk_rename_find_input")
                    )
                    VeloTextField(
                        value = replaceText,
                        onValueChange = { replaceText = it },
                        placeholder = str(R.string.bulk_rename_replace_hint),
                        modifier = Modifier.testTag("bulk_rename_replace_input")
                    )
                }
                BulkRenameMode.PREFIX -> {
                    VeloTextField(
                        value = prefixText,
                        onValueChange = { prefixText = it },
                        placeholder = str(R.string.bulk_rename_prefix_hint),
                        modifier = Modifier.testTag("bulk_rename_prefix_input")
                    )
                }
                BulkRenameMode.SUFFIX -> {
                    VeloTextField(
                        value = suffixText,
                        onValueChange = { suffixText = it },
                        placeholder = str(R.string.bulk_rename_suffix_hint),
                        modifier = Modifier.testTag("bulk_rename_suffix_input")
                    )
                }
                BulkRenameMode.SEQUENTIAL -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        VeloTextField(
                            value = seqBase,
                            onValueChange = { seqBase = it },
                            placeholder = str(R.string.bulk_rename_seq_base_hint),
                            modifier = Modifier.weight(1f).testTag("bulk_rename_seq_base")
                        )
                        VeloTextField(
                            value = seqStartText,
                            onValueChange = { seqStartText = it.filter { c -> c.isDigit() }.take(4) },
                            placeholder = "1",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(80.dp).testTag("bulk_rename_seq_start")
                        )
                    }
                }
            }

            Text(
                text = str(R.string.bulk_rename_preview_title),
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 190.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                previews.take(12).forEach { item ->
                    VeloBentoCard(
                        tone = VeloCardTone.Low,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = item.oldTitle,
                            style = VeloDS.type.caption,
                            color = colors.textMuted,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "→ ${item.newBaseName}",
                            style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.accent,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                VeloButton(
                    text = str(R.string.action_cancel),
                    variant = VeloButtonVariant.Secondary,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                VeloButton(
                    text = str(R.string.bulk_rename_apply),
                    leadingIcon = VeloIcons.Check,
                    variant = VeloButtonVariant.Primary,
                    accentColor = VeloDS.sections.library.primary,
                    onClick = { onApply(activeRule) },
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("bulk_rename_apply_btn")
                )
            }
        }
    }
}
