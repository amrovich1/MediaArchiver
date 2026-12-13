package com.mediaarchiver.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.mediaarchiver.R
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.engine.detectPlatform
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.ui.theme.VeloNumericStyle
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.DateFilterPreset
import com.mediaarchiver.ui.viewmodel.DateUnit
import com.mediaarchiver.ui.viewmodel.LibraryFilter
import com.mediaarchiver.ui.viewmodel.LibraryFilterState
import com.mediaarchiver.ui.viewmodel.LibrarySort
import com.mediaarchiver.ui.viewmodel.LibraryViewModel
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onPlayTask: (DownloadTaskEntity) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tasks by viewModel.filteredTasks.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val availablePlatforms by viewModel.availablePlatforms.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var deleteTarget by remember { mutableStateOf<DownloadTaskEntity?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var showFiltersSheet by remember { mutableStateOf(false) }

    val copiedMsg = str(R.string.copied_to_clipboard)
    val unavailableMsg = str(R.string.file_unavailable)
    val redownloadMsg = str(R.string.status_redownloading)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = str(R.string.nav_library),
                    style = MaterialTheme.typography.headlineSmall
                )
                if (tasks.isNotEmpty()) {
                    TextButton(
                        onClick = { showClearAllDialog = true },
                        modifier = Modifier.testTag("library_clear_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = str(R.string.library_clear_all),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Search bar + Calm-Neon Filters button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = viewModel::onSearchQueryChange,
                    placeholder = { Text(str(R.string.library_search_hint)) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = str(R.string.action_clear))
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("library_search_field")
                )

                val hasActiveFilters = filterState.activeFilterCount > 0
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (hasActiveFilters) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .heightIn(min = 54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            1.dp,
                            if (hasActiveFilters) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { showFiltersSheet = true }
                        .testTag("library_open_filters_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = str(R.string.library_filters_button),
                            tint = if (hasActiveFilters) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        if (hasActiveFilters) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = filterState.activeFilterCount.toString(),
                                    style = VeloNumericStyle.copy(
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Quick Filter Chips Row (existing filters preserved + Reset pill when advanced active)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val filterLabels = listOf(
                    LibraryFilter.ALL to str(R.string.filter_all),
                    LibraryFilter.COMPLETED to str(R.string.filter_completed),
                    LibraryFilter.FAILED to str(R.string.filter_failed),
                    LibraryFilter.VIDEO to str(R.string.filter_video),
                    LibraryFilter.AUDIO to str(R.string.filter_audio),
                    LibraryFilter.CLIPPED to str(R.string.filter_clipped)
                )
                filterLabels.forEach { (item, label) ->
                    FilterChip(
                        selected = filterState.statusFilter == item,
                        onClick = { viewModel.onFilterChange(item) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("library_filter_${item.name.lowercase()}")
                    )
                }
                if (filterState.activeFilterCount > 0) {
                    TextButton(
                        onClick = viewModel::resetFilters,
                        modifier = Modifier.testTag("library_reset_filters_quick")
                    ) {
                        Text(str(R.string.filter_reset_all))
                    }
                }
            }

            if (tasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(68.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.VideoLibrary,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Text(
                            text = str(R.string.library_empty_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = str(R.string.library_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(tasks, key = { it.id }) { task ->
                        LibraryTaskCard(
                            task = task,
                            onPlay = {
                                if (!task.outputUri.isNullOrBlank()) {
                                    onPlayTask(task)
                                } else {
                                    onShowMessage(unavailableMsg)
                                }
                            },
                            onShare = {
                                val uriStr = task.outputUri
                                if (!uriStr.isNullOrBlank()) {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = if (task.isAudioOnly) "audio/*" else "video/*"
                                        putExtra(Intent.EXTRA_STREAM, Uri.parse(uriStr))
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, task.title))
                                } else {
                                    onShowMessage(unavailableMsg)
                                }
                            },
                            onCopyLink = {
                                clipboard.setText(AnnotatedString(task.url))
                                onShowMessage(copiedMsg)
                            },
                            onRedownload = {
                                viewModel.redownloadTask(task)
                                onShowMessage(redownloadMsg)
                            },
                            onDeleteRequest = { deleteTarget = task }
                        )
                    }
                }
            }
        }
    }

    if (showFiltersSheet) {
        LibraryFiltersBottomSheet(
            filterState = filterState,
            availablePlatforms = availablePlatforms,
            onDismiss = { showFiltersSheet = false },
            onStatusChange = viewModel::onFilterChange,
            onPlaylistOnlyChange = viewModel::onPlaylistOnlyChange,
            onPlatformChange = viewModel::onPlatformFilterChange,
            onDatePresetChange = viewModel::onDatePresetChange,
            onCustomDateAmountChange = viewModel::onCustomDateAmountChange,
            onCustomDateUnitChange = viewModel::onCustomDateUnitChange,
            onSortChange = viewModel::onSortChange,
            onReset = viewModel::resetFilters
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text(str(R.string.library_clear_confirm_title)) },
            text = { Text(str(R.string.library_clear_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllHistory()
                        showClearAllDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(str(R.string.library_clear_all))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearAllDialog = false }) {
                    Text(str(R.string.action_cancel))
                }
            }
        )
    }

    deleteTarget?.let { target ->
        ModalBottomSheet(onDismissRequest = { deleteTarget = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = target.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!target.outputUri.isNullOrBlank()) {
                    Button(
                        onClick = {
                            viewModel.deleteItem(target, deleteMediaFile = true)
                            deleteTarget = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_file_and_history")
                    ) {
                        Text(str(R.string.action_delete_file))
                    }
                }
                OutlinedButton(
                    onClick = {
                        viewModel.deleteItem(target, deleteMediaFile = false)
                        deleteTarget = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .testTag("delete_history_only")
                ) {
                    Text(str(R.string.action_delete_record))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LibraryFiltersBottomSheet(
    filterState: LibraryFilterState,
    availablePlatforms: List<String>,
    onDismiss: () -> Unit,
    onStatusChange: (LibraryFilter) -> Unit,
    onPlaylistOnlyChange: (Boolean) -> Unit,
    onPlatformChange: (String?) -> Unit,
    onDatePresetChange: (DateFilterPreset) -> Unit,
    onCustomDateAmountChange: (Int) -> Unit,
    onCustomDateUnitChange: (DateUnit) -> Unit,
    onSortChange: (LibrarySort) -> Unit,
    onReset: () -> Unit
) {
    var customAmountText by remember(filterState.customDateAmount) {
        mutableStateOf(filterState.customDateAmount.toString())
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = str(R.string.library_filters_title),
                    style = MaterialTheme.typography.titleLarge
                )
                TextButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("sheet_reset_filters")
                ) {
                    Text(str(R.string.filter_reset_all))
                }
            }

            // 1. Status & Type
            Text(
                text = str(R.string.filter_section_type),
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val statusItems = listOf(
                    LibraryFilter.ALL to str(R.string.filter_all),
                    LibraryFilter.COMPLETED to str(R.string.filter_completed),
                    LibraryFilter.FAILED to str(R.string.filter_failed),
                    LibraryFilter.VIDEO to str(R.string.filter_video),
                    LibraryFilter.AUDIO to str(R.string.filter_audio),
                    LibraryFilter.CLIPPED to str(R.string.filter_clipped)
                )
                statusItems.forEach { (item, label) ->
                    FilterChip(
                        selected = filterState.statusFilter == item,
                        onClick = { onStatusChange(item) },
                        label = { Text(label) }
                    )
                }
                FilterChip(
                    selected = filterState.playlistOnly,
                    onClick = { onPlaylistOnlyChange(!filterState.playlistOnly) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.PlaylistPlay,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(str(R.string.filter_playlists_only)) },
                    modifier = Modifier.testTag("filter_playlists_only")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // 2. Source Platform
            Text(
                text = str(R.string.filter_section_platform),
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterState.selectedPlatform == null,
                    onClick = { onPlatformChange(null) },
                    label = { Text(str(R.string.filter_platform_all)) },
                    modifier = Modifier.testTag("filter_platform_all")
                )
                availablePlatforms.forEach { platform ->
                    FilterChip(
                        selected = filterState.selectedPlatform.equals(platform, ignoreCase = true),
                        onClick = { onPlatformChange(platform) },
                        label = { Text(platform, style = VeloNumericStyle) },
                        modifier = Modifier.testTag("filter_platform_$platform")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // 3. Date Range (Days / Months / Years)
            Text(
                text = str(R.string.filter_section_date),
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val dateItems = listOf(
                    DateFilterPreset.ALL to str(R.string.filter_date_any),
                    DateFilterPreset.LAST_24H to str(R.string.filter_date_24h),
                    DateFilterPreset.LAST_7D to str(R.string.filter_date_7d),
                    DateFilterPreset.LAST_30D to str(R.string.filter_date_30d),
                    DateFilterPreset.LAST_YEAR to str(R.string.filter_date_1y),
                    DateFilterPreset.CUSTOM to str(R.string.filter_date_custom)
                )
                dateItems.forEach { (preset, label) ->
                    FilterChip(
                        selected = filterState.datePreset == preset,
                        onClick = { onDatePresetChange(preset) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("filter_date_${preset.name.lowercase()}")
                    )
                }
            }

            if (filterState.datePreset == DateFilterPreset.CUSTOM) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customAmountText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(4)
                            customAmountText = digits
                            val parsed = digits.toIntOrNull()
                            if (parsed != null && parsed > 0) {
                                onCustomDateAmountChange(parsed)
                            }
                        },
                        label = { Text(str(R.string.filter_date_last_n)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .width(96.dp)
                            .testTag("filter_custom_date_amount")
                    )
                    val unitItems = listOf(
                        DateUnit.DAYS to str(R.string.date_unit_days),
                        DateUnit.MONTHS to str(R.string.date_unit_months),
                        DateUnit.YEARS to str(R.string.date_unit_years)
                    )
                    unitItems.forEach { (unit, label) ->
                        FilterChip(
                            selected = filterState.customDateUnit == unit,
                            onClick = { onCustomDateUnitChange(unit) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("filter_date_unit_${unit.name.lowercase()}")
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // 4. Sort Order
            Text(
                text = str(R.string.filter_section_sort),
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val sortItems = listOf(
                    LibrarySort.NEWEST to str(R.string.sort_newest),
                    LibrarySort.OLDEST to str(R.string.sort_oldest),
                    LibrarySort.LARGEST to str(R.string.sort_largest),
                    LibrarySort.TITLE to str(R.string.sort_title)
                )
                sortItems.forEach { (sort, label) ->
                    FilterChip(
                        selected = filterState.sort == sort,
                        onClick = { onSortChange(sort) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("filter_sort_${sort.name.lowercase()}")
                    )
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 20.dp)
                    .testTag("filters_sheet_apply_button")
            ) {
                Text(str(R.string.action_apply_filters))
            }
        }
    }
}

@Composable
private fun LibraryTaskCard(
    task: DownloadTaskEntity,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onRedownload: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val isFailed = task.status == TaskStatus.FAILED
    val statusColor = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val statusText = if (isFailed) str(R.string.phase_failed) else str(R.string.phase_completed)
    val platformName = task.platform.ifBlank { detectPlatform(task.url) }
    val timestamp = if (task.completedAt > 0L) task.completedAt else task.createdAt
    val dateLabel = remember(timestamp) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(timestamp))
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (isFailed) MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                RoundedCornerShape(18.dp)
            )
            .clickable(enabled = !isFailed) { onPlay() }
            .testTag("library_card_${task.id}")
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
                        .size(width = 84.dp, height = 58.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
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
                            imageVector = if (task.isAudioOnly) Icons.Rounded.AudioFile else Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = statusColor
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = platformName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        val metaParts = buildList {
                            add(if (task.isAudioOnly) task.targetFormat.uppercase() else "${task.maxHeight}p")
                            if (task.fileSizeBytes > 0) add(formatBytes(task.fileSizeBytes))
                            if (task.hasClip) add("${formatTime(task.clipStartSec)}-${formatTime(task.clipEndSec)}")
                        }
                        Text(
                            text = metaParts.joinToString(" • "),
                            style = VeloNumericStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (task.isFromPlaylist) {
                            Text(
                                text = "• ${task.playlistTitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Saved Link Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = task.url,
                    style = VeloNumericStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (isFailed && task.errorMessage.isNotBlank()) {
                Text(
                    text = task.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isFailed) {
                    FilledTonalButton(
                        onClick = onPlay,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("play_task_${task.id}")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(str(R.string.action_play))
                    }
                }

                FilledTonalButton(
                    onClick = onRedownload,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("redownload_task_${task.id}")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(str(R.string.action_redownload))
                }

                if (!isFailed) {
                    IconButton(onClick = onShare, modifier = Modifier.testTag("share_task_${task.id}")) {
                        Icon(Icons.Rounded.Share, contentDescription = str(R.string.action_share))
                    }
                }
                IconButton(onClick = onCopyLink, modifier = Modifier.testTag("copy_task_${task.id}")) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = str(R.string.action_copy_url))
                }
                IconButton(onClick = onDeleteRequest, modifier = Modifier.testTag("delete_task_${task.id}")) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = str(R.string.action_remove),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
