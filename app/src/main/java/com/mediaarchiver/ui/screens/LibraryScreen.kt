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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.mediaarchiver.R
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.ui.theme.VeloNumericStyle
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.LibraryFilter
import com.mediaarchiver.ui.viewmodel.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onPlayTask: (DownloadTaskEntity) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tasks by viewModel.filteredTasks.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var deleteTarget by remember { mutableStateOf<DownloadTaskEntity?>(null) }

    val copiedMsg = str(R.string.copied_to_clipboard)
    val unavailableMsg = str(R.string.file_unavailable)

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
            Text(
                text = str(R.string.nav_library),
                style = MaterialTheme.typography.headlineSmall
            )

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
                    .fillMaxWidth()
                    .testTag("library_search_field")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val filterLabels = listOf(
                    LibraryFilter.ALL to str(R.string.filter_all),
                    LibraryFilter.VIDEO to str(R.string.filter_video),
                    LibraryFilter.AUDIO to str(R.string.filter_audio),
                    LibraryFilter.CLIPPED to str(R.string.filter_clipped),
                    LibraryFilter.FAILED to str(R.string.filter_failed)
                )
                filterLabels.forEach { (item, label) ->
                    FilterChip(
                        selected = filter == item,
                        onClick = { viewModel.onFilterChange(item) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("library_filter_${item.name.lowercase()}")
                    )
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
                            onRetry = { viewModel.retryTask(task.id) },
                            onDeleteRequest = { deleteTarget = task }
                        )
                    }
                }
            }
        }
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

@Composable
private fun LibraryTaskCard(
    task: DownloadTaskEntity,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onRetry: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val isFailed = task.status == TaskStatus.FAILED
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
                            tint = MaterialTheme.colorScheme.primary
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
                    val metaParts = buildList {
                        add(if (task.isAudioOnly) task.targetFormat.uppercase() else "${task.maxHeight}p")
                        if (task.fileSizeBytes > 0) add(formatBytes(task.fileSizeBytes))
                        if (task.hasClip) add("${formatTime(task.clipStartSec)}-${formatTime(task.clipEndSec)}")
                    }
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = VeloNumericStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            }

            if (isFailed && task.errorMessage.isNotBlank()) {
                Text(
                    text = task.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (task.displayPath.isNotBlank()) {
                Text(
                    text = task.displayPath,
                    style = VeloNumericStyle.copy(color = MaterialTheme.colorScheme.primary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isFailed) {
                    FilledTonalButton(
                        onClick = onRetry,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("retry_task_${task.id}")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(str(R.string.action_retry))
                    }
                } else {
                    FilledTonalButton(
                        onClick = onPlay,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("play_task_${task.id}")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(str(R.string.action_play))
                    }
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
