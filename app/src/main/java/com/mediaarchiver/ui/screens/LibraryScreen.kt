@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.mediaarchiver.ui.screens

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediaarchiver.R
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.EngineKind
import com.mediaarchiver.security.BiometricAuthHelper
import com.mediaarchiver.security.VaultPinUnlockOutcome
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.ui.designsystem.VeloAssetSlots
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.designsystem.VeloEmptyState
import com.mediaarchiver.ui.designsystem.VeloIconButton
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLayoutToggleButton
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSearchField
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.DateGroupBucket
import com.mediaarchiver.ui.viewmodel.LibraryFilter
import com.mediaarchiver.ui.viewmodel.LibraryLayoutMode
import com.mediaarchiver.ui.viewmodel.LibrarySection
import com.mediaarchiver.ui.viewmodel.LibraryViewModel

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onPlayTask: (DownloadTaskEntity, Boolean) -> Unit,
    onPlayLocalUri: (Uri) -> Unit = {},
    onShowMessage: (String) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val allPublicTasks by viewModel.allPublicLibraryTasks.collectAsStateWithLifecycle()
    val tasks by viewModel.filteredTasks.collectAsStateWithLifecycle()
    val sections by viewModel.groupedSections.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val layoutMode by viewModel.layoutMode.collectAsStateWithLifecycle()
    val grouping by viewModel.grouping.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val detailTask by viewModel.detailTask.collectAsStateWithLifecycle()
    val availablePlatforms by viewModel.availablePlatforms.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val taskTagsMap by viewModel.taskTagsMap.collectAsStateWithLifecycle()
    val smartSearches by viewModel.smartSearches.collectAsStateWithLifecycle()
    val vaultHealth by viewModel.vaultHealth.collectAsStateWithLifecycle()
    val isScanningHealth by viewModel.isScanningHealth.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val trashTasks by viewModel.trashTasks.collectAsStateWithLifecycle()
    val trashRetentionDays by viewModel.trashRetentionDays.collectAsStateWithLifecycle()
    val requireBiometricForVault by viewModel.requireBiometricForVault.collectAsStateWithLifecycle()
    val privateVaultUnlocked by viewModel.privateVaultUnlocked.collectAsStateWithLifecycle()
    val lastRenameOutcome by viewModel.lastRenameOutcome.collectAsStateWithLifecycle()
    val duplicateGroups by viewModel.duplicateGroups.collectAsStateWithLifecycle()

    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val tagById = remember(tags) { tags.associateBy { it.id } }

    var deleteTarget by remember { mutableStateOf<DownloadTaskEntity?>(null) }
    var renameTarget by remember { mutableStateOf<DownloadTaskEntity?>(null) }
    var showMultiDeleteSheet by remember { mutableStateOf(false) }
    var showBulkRenameSheet by remember { mutableStateOf(false) }
    var showTrashSheet by remember { mutableStateOf(false) }
    var lastTrashedIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showManageOrgSheet by remember { mutableStateOf(false) }
    var showSaveSmartSearchDialog by remember { mutableStateOf(false) }
    var showVaultStatsSheet by remember { mutableStateOf(false) }
    var showSubscriptionsSheet by remember { mutableStateOf(false) }
    var showVaultPinPrompt by remember { mutableStateOf(false) }
    var vaultPinEntry by remember { mutableStateOf("") }
    var showQuickFilters by rememberSaveable { mutableStateOf(false) }

    val copiedMsg = str(R.string.copied_to_clipboard)
    val unavailableMsg = str(R.string.file_unavailable)
    val redownloadMsg = str(R.string.status_redownloading)
    val notesSavedMsg = str(R.string.detail_notes_saved)
    val smartSearchSavedMsg = str(R.string.smart_search_saved_toast)
    val smartSearchRemovedMsg = str(R.string.smart_search_deleted_toast)
    val cleanedToastFmt = str(R.string.stats_cleaned_toast)
    val cacheClearedFmt = str(R.string.settings_cache_cleared)
    val subCheckingMsg = str(R.string.sub_checking_now)
    val linkRefreshedMsg = str(R.string.link_refreshed_toast)
    val linkRefreshFailedMsg = str(R.string.link_refresh_failed_toast)
    val renamedToast = str(R.string.rename_success_toast)
    val renameFailedToast = str(R.string.rename_failed_toast)
    val bulkRenamedToastFmt = str(R.string.bulk_rename_done_fmt)
    val trashMovedToast = str(R.string.trash_moved_toast)
    val trashRestoredToast = str(R.string.trash_restored_toast)
    val trashEmptiedFmt = str(R.string.trash_emptied_toast)
    val addedToVaultMsg = str(R.string.private_vault_added_toast)
    val removedFromVaultMsg = str(R.string.private_vault_removed_toast)
    val vaultFailMsg = if (LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar") "تعذّر نقل الملف. لم يُحذف أي شيء" else "Couldn’t move the file. Nothing was deleted"
    val biometricTitle = str(R.string.private_vault_unlock_title)
    val biometricSubtitle = str(R.string.private_vault_unlock_subtitle)
    val biometricCancel = str(R.string.action_cancel)
    val selectionMode = selectedIds.isNotEmpty()
    val localMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        if (pickedUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onPlayLocalUri(pickedUri)
        }
    }

    fun selectStatusFilter(target: LibraryFilter) {
        if (target == LibraryFilter.PRIVATE_VAULT && !privateVaultUnlocked) {
            if (VeloSecurePrefs.hasVaultPinConfigured(context)) {
                vaultPinEntry = ""
                showVaultPinPrompt = true
                return
            }
            if (requireBiometricForVault && !VeloSecurePrefs.hasVaultDecoy(context)) {
                val activity = context.findLibraryFragmentActivity()
                if (activity != null && BiometricAuthHelper.isAvailable(activity)) {
                    BiometricAuthHelper.authenticate(
                        activity = activity,
                        title = biometricTitle,
                        subtitle = biometricSubtitle,
                        negativeText = biometricCancel,
                        onSuccess = {
                            viewModel.setDecoyVaultMode(false)
                            viewModel.setPrivateVaultUnlocked(true)
                            viewModel.onFilterChange(LibraryFilter.PRIVATE_VAULT)
                        },
                        onError = { err -> onShowMessage(err) }
                    )
                    return
                }
            }
        }
        viewModel.onFilterChange(target)
    }

    val activeCategory = filterState.mediaType
    val inCategoryPage = activeCategory != com.mediaarchiver.ui.viewmodel.LibraryMediaType.ALL

    if (selectionMode && detailTask == null) {
        BackHandler { viewModel.clearSelection() }
    } else if (inCategoryPage && detailTask == null) {
        BackHandler {
            viewModel.onSearchQueryChange("")
            viewModel.resetFilters()
            viewModel.clearMediaType()
        }
    }

    val searching = query.isNotBlank() || filterState.narrowCount > 0
    if (!inCategoryPage && !selectionMode && searching && detailTask == null) {
        BackHandler {
            viewModel.onSearchQueryChange("")
            viewModel.resetFilters()
        }
    }

    fun playItem(task: DownloadTaskEntity, forceAudioOnly: Boolean) {
        val uriStr = task.outputUri
        if (uriStr.isNullOrBlank()) {
            onShowMessage(unavailableMsg)
            return
        }
        val mimeLower = task.mimeType.lowercase()
        val extLower = task.targetFormat.lowercase()
        val isNonAvDirect = task.engineKind == EngineKind.DIRECT &&
            !mimeLower.startsWith("video/") &&
            !mimeLower.startsWith("audio/") &&
            extLower !in setOf(
                "mp4", "mkv", "webm", "mov", "m4v", "avi", "flv", "ts", "mts", "m2ts",
                "wmv", "3gp", "3g2", "ogv", "mpeg", "mpg",
                "mp3", "m4a", "opus", "flac", "ogg", "wav", "aac", "wma", "amr", "aiff", "alac", "ape"
            )
        if (isNonAvDirect) {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(uriStr), task.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val launched = runCatching {
                context.startActivity(Intent.createChooser(viewIntent, task.title))
                true
            }.getOrDefault(false)
            if (!launched) onShowMessage(unavailableMsg)
        } else {
            onPlayTask(task, forceAudioOnly)
        }
    }

    fun shareItem(task: DownloadTaskEntity) {
        val uriStr = task.outputUri
        if (!uriStr.isNullOrBlank()) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = task.mimeType.ifBlank {
                    if (task.isAudioOnly) "audio/*" else "video/*"
                }
                putExtra(Intent.EXTRA_STREAM, Uri.parse(uriStr))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, task.title))
        } else {
            onShowMessage(unavailableMsg)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = detailTask,
                transitionSpec = {
                    fadeIn(VeloMotion.shortTween(reduceMotion)) togetherWith
                        fadeOut(VeloMotion.shortTween(reduceMotion))
                },
                label = "library_detail_transition"
            ) { currentDetail ->
                if (currentDetail != null) {
                    LibraryDetailScreen(
                        task = currentDetail,
                        collections = collections,
                        tags = tags,
                        attachedTagIds = taskTagsMap[currentDetail.id].orEmpty(),
                        animatedVisibilityScope = this@AnimatedContent,
                        onBack = viewModel::closeDetail,
                        onToggleFavorite = { viewModel.toggleFavorite(currentDetail) },
                        onAssignCollection = { colId -> viewModel.assignCollection(currentDetail.id, colId) },
                        onToggleTag = { tagId -> viewModel.toggleTaskTag(currentDetail.id, tagId) },
                        onSaveNotes = { notes ->
                            viewModel.updateNotes(currentDetail.id, notes)
                            onShowMessage(notesSavedMsg)
                        },
                        onOpenOrgManager = { showManageOrgSheet = true },
                        onPlayVideoOrAudio = { playItem(currentDetail, currentDetail.isAudioOnly) },
                        onPlayAudioOnly = { playItem(currentDetail, true) },
                        onShare = { shareItem(currentDetail) },
                        onCopyLink = {
                            clipboard.setText(AnnotatedString(currentDetail.url))
                            onShowMessage(copiedMsg)
                        },
                        onRedownload = {
                            viewModel.redownloadTask(currentDetail)
                            onShowMessage(redownloadMsg)
                        },
                        onRetryLowerQuality = {
                            viewModel.retryWithLowerQuality(currentDetail.id)
                            onShowMessage(redownloadMsg)
                        },
                        onRefreshLink = {
                            viewModel.refreshExpiredLink(currentDetail.id) { ok ->
                                onShowMessage(if (ok) linkRefreshedMsg else linkRefreshFailedMsg)
                            }
                        },
                        onCopyText = { txt ->
                            clipboard.setText(AnnotatedString(txt))
                            onShowMessage(copiedMsg)
                        },
                        onOpenPrivacySettings = {
                            viewModel.closeDetail()
                            onOpenSettings()
                        },
                        onRenameRequest = { renameTarget = currentDetail },
                        onTogglePrivateVault = {
                            viewModel.togglePrivateVault(currentDetail, onFail = { onShowMessage(vaultFailMsg) }) { nowPrivate ->
                                onShowMessage(if (nowPrivate) addedToVaultMsg else removedFromVaultMsg)
                            }
                        },
                        onDeleteRequest = { deleteTarget = currentDetail }
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 840.dp)
                                .fillMaxSize()
                                .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                        ) {
                            // Top Bar: Contextual Multi-Select OR Category Sub-Page Header OR Normal Library Header
                            val isArLib = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
                            val libraryAccent = VeloDS.sections.library.primary
                            if (selectionMode) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(VeloRadii.md))
                                        .background(VeloDS.sections.library.soft(colors.isDark))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        VeloIconButton(
                                            icon = VeloIcons.Close,
                                            contentDescription = str(R.string.action_cancel),
                                            onClick = viewModel::clearSelection,
                                            accentColor = libraryAccent,
                                            modifier = Modifier.testTag("library_selection_close")
                                        )
                                        Text(
                                            text = str(R.string.library_selected_count, selectedIds.size),
                                            style = VeloDS.type.title,
                                            color = libraryAccent
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        VeloIconButton(
                                            icon = VeloIcons.SelectAll,
                                            contentDescription = str(R.string.playlist_select_all),
                                            onClick = viewModel::selectAllVisible,
                                            accentColor = libraryAccent,
                                            modifier = Modifier.testTag("library_selection_all")
                                        )
                                        VeloIconButton(
                                            icon = VeloIcons.Rename,
                                            contentDescription = str(R.string.bulk_rename_title, selectedIds.size),
                                            onClick = { showBulkRenameSheet = true },
                                            accentColor = libraryAccent,
                                            modifier = Modifier.testTag("library_selection_rename")
                                        )
                                        VeloIconButton(
                                            icon = VeloIcons.Refresh,
                                            contentDescription = str(R.string.action_redownload),
                                            onClick = {
                                                viewModel.redownloadSelected()
                                                onShowMessage(redownloadMsg)
                                            },
                                            accentColor = libraryAccent,
                                            modifier = Modifier.testTag("library_selection_redownload")
                                        )
                                        VeloIconButton(
                                            icon = VeloIcons.Delete,
                                            contentDescription = str(R.string.action_remove),
                                            onClick = { showMultiDeleteSheet = true },
                                            accentColor = colors.danger,
                                            modifier = Modifier.testTag("library_selection_delete")
                                        )
                                    }
                                }
                            } else if (inCategoryPage) {
                                val catTitle = when (activeCategory) {
                                    com.mediaarchiver.ui.viewmodel.LibraryMediaType.VIDEO -> if (isArLib) "فيديوهات" else "Videos"
                                    com.mediaarchiver.ui.viewmodel.LibraryMediaType.AUDIO -> if (isArLib) "صوتيات" else "Audio"
                                    com.mediaarchiver.ui.viewmodel.LibraryMediaType.IMAGE -> if (isArLib) "صور" else "Images"
                                    com.mediaarchiver.ui.viewmodel.LibraryMediaType.PDF -> if (isArLib) "ملفات PDF" else "PDF Files"
                                    com.mediaarchiver.ui.viewmodel.LibraryMediaType.ZIP -> if (isArLib) "ملفات ZIP" else "ZIP Archives"
                                    else -> if (isArLib) "أخرى" else "Other Files"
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
                                        VeloIconButton(
                                            icon = VeloIcons.Back,
                                            contentDescription = str(R.string.onboarding_back),
                                            onClick = {
                                                viewModel.onSearchQueryChange("")
                                                viewModel.resetFilters()
                                                viewModel.clearMediaType()
                                            },
                                            accentColor = libraryAccent,
                                            modifier = Modifier.testTag("library_category_back")
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = catTitle,
                                                style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold),
                                                color = colors.textPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isArLib) "${tasks.size} ملف" else "${tasks.size} items",
                                                style = VeloDS.type.caption,
                                                color = colors.textSecondary,
                                                maxLines = 2
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        VeloLayoutToggleButton(
                                            isGrid = layoutMode == LibraryLayoutMode.GRID,
                                            onToggle = viewModel::toggleLayoutMode,
                                            accentColor = libraryAccent,
                                            isArabic = isArLib,
                                            modifier = Modifier.testTag("library_layout_toggle")
                                        )
                                        if (tasks.isNotEmpty()) {
                                            VeloIconButton(
                                                icon = VeloIcons.DeleteSweep,
                                                contentDescription = str(R.string.library_clear_all),
                                                onClick = { showClearAllDialog = true },
                                                accentColor = colors.danger,
                                                modifier = Modifier.testTag("library_clear_all_button")
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = str(R.string.nav_library),
                                                style = VeloDS.type.display.copy(lineHeight = 1.4.em),
                                                color = colors.textPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (allPublicTasks.isNotEmpty()) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(VeloRadii.pill))
                                                        .background(libraryAccent.copy(alpha = 0.14f))
                                                        .border(1.dp, libraryAccent.copy(alpha = 0.35f), RoundedCornerShape(VeloRadii.pill))
                                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                                ) {
                                                    Text(
                                                        text = allPublicTasks.size.toString(),
                                                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                                                        color = libraryAccent
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = if (isArLib) "كل ما قمت بتحميله، مرتب وجاهز" else "Everything you downloaded, organized",
                                            style = VeloDS.type.caption,
                                            color = colors.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    VeloButton(
                                        text = str(R.string.library_open_device_media),
                                        leadingIcon = VeloIcons.Play,
                                        variant = VeloButtonVariant.Secondary,
                                        compact = true,
                                        accentColor = libraryAccent,
                                        onClick = { localMediaLauncher.launch(arrayOf("video/*", "audio/*")) },
                                        modifier = Modifier.testTag("library_open_device_media_button")
                                    )
                                }

                                // Balanced Non-Scrolling 4-Tile Quick Action Strip (Trash / Storage / Vault / Subs)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LibraryQuickIconTile(
                                        label = if (isArLib) "المهملات" else "Trash",
                                        icon = VeloIcons.Restore,
                                        accentColor = colors.warning,
                                        badgeCount = trashTasks.size,
                                        testTag = "library_trash_button",
                                        modifier = Modifier.weight(1f),
                                        onClick = { showTrashSheet = true }
                                    )
                                    LibraryQuickIconTile(
                                        label = if (isArLib) "التخزين" else "Storage",
                                        icon = VeloIcons.BarChart,
                                        accentColor = VeloDS.sections.browser.primary,
                                        testTag = "library_stats_button",
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            viewModel.refreshVaultHealth()
                                            showVaultStatsSheet = true
                                        }
                                    )
                                    LibraryQuickIconTile(
                                        label = if (isArLib) "الخزنة السرية" else "Secret Vault",
                                        icon = VeloIcons.Vault,
                                        accentColor = VeloDS.sections.accounts.primary,
                                        testTag = "library_vault_button",
                                        modifier = Modifier.weight(1f),
                                        onClick = onOpenVault
                                    )
                                    LibraryQuickIconTile(
                                        label = if (isArLib) "الاشتراكات" else "Subs",
                                        icon = VeloIcons.Subscriptions,
                                        accentColor = libraryAccent,
                                        testTag = "library_subscriptions_button",
                                        modifier = Modifier.weight(1f),
                                        onClick = { showSubscriptionsSheet = true }
                                    )
                                }
                            }

                            // Search, sort and filters: everything at the root, this section inside a section
                            val hasActiveFilters = filterState.narrowCount > 0 || grouping != com.mediaarchiver.ui.viewmodel.LibraryGrouping.NONE
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(colors.surface)
                                    .border(1.dp, colors.hairline, RoundedCornerShape(20.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VeloSearchField(
                                    query = query,
                                    onQueryChange = viewModel::onSearchQueryChange,
                                    placeholder = str(R.string.library_search_hint),
                                    clearContentDescription = str(R.string.action_clear),
                                    modifier = Modifier.fillMaxWidth().testTag("library_search_field")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    com.mediaarchiver.ui.designsystem.VeloDropdownField(
                                        label = "",
                                        leadingIcon = VeloIcons.ListView,
                                        selected = filterState.sort,
                                        options = listOf(
                                            com.mediaarchiver.ui.designsystem.VeloDropdownOption(
                                                com.mediaarchiver.ui.viewmodel.LibrarySort.NEWEST,
                                                if (isArLib) "الأحدث" else "Newest"
                                            ),
                                            com.mediaarchiver.ui.designsystem.VeloDropdownOption(
                                                com.mediaarchiver.ui.viewmodel.LibrarySort.OLDEST,
                                                if (isArLib) "الأقدم" else "Oldest"
                                            ),
                                            com.mediaarchiver.ui.designsystem.VeloDropdownOption(
                                                com.mediaarchiver.ui.viewmodel.LibrarySort.LARGEST,
                                                if (isArLib) "الأكبر" else "Largest"
                                            ),
                                            com.mediaarchiver.ui.designsystem.VeloDropdownOption(
                                                com.mediaarchiver.ui.viewmodel.LibrarySort.TITLE,
                                                if (isArLib) "الاسم" else "Title"
                                            )
                                        ),
                                        onSelect = viewModel::onSortChange,
                                        accentColor = libraryAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    VeloButton(
                                        text = str(R.string.library_filters_button),
                                        leadingIcon = VeloIcons.Tune,
                                        variant = if (hasActiveFilters) VeloButtonVariant.Primary else VeloButtonVariant.Secondary,
                                        accentColor = libraryAccent,
                                        onClick = { showFiltersSheet = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(54.dp)
                                            .testTag("library_open_filters_button")
                                    )
                                }
                            }

                            if (!inCategoryPage && !selectionMode && !searching) {
                                // Main Library Body: Purely 5 Colored 3D Category Cards (Zero Recent section!)
                                val videoCount = allPublicTasks.count { com.mediaarchiver.ui.viewmodel.classifyLibraryCategory(it) == com.mediaarchiver.ui.viewmodel.LibraryMediaType.VIDEO }
                                val audioCount = allPublicTasks.count { com.mediaarchiver.ui.viewmodel.classifyLibraryCategory(it) == com.mediaarchiver.ui.viewmodel.LibraryMediaType.AUDIO }
                                val imageCount = allPublicTasks.count { com.mediaarchiver.ui.viewmodel.classifyLibraryCategory(it) == com.mediaarchiver.ui.viewmodel.LibraryMediaType.IMAGE }
                                val pdfCount = allPublicTasks.count { com.mediaarchiver.ui.viewmodel.classifyLibraryCategory(it) == com.mediaarchiver.ui.viewmodel.LibraryMediaType.PDF }
                                val zipCount = allPublicTasks.count { com.mediaarchiver.ui.viewmodel.classifyLibraryCategory(it) == com.mediaarchiver.ui.viewmodel.LibraryMediaType.ZIP }
                                val otherCount = allPublicTasks.count { com.mediaarchiver.ui.viewmodel.classifyLibraryCategory(it) == com.mediaarchiver.ui.viewmodel.LibraryMediaType.OTHER }

                                Column(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)) {
                                        LibraryFolderCard(
                                            title = if (isArLib) "فيديوهات" else "Videos",
                                            count = videoCount,
                                            icon = VeloIcons.Video,
                                            palette = VeloDS.sections.library,
                                            modifier = Modifier.weight(1f).testTag("library_cat_video"),
                                            isArabic = isArLib,
                                            onClick = { viewModel.onMediaTypeChange(com.mediaarchiver.ui.viewmodel.LibraryMediaType.VIDEO) }
                                        )
                                        LibraryFolderCard(
                                            title = if (isArLib) "صوتيات" else "Audio",
                                            count = audioCount,
                                            icon = VeloIcons.Audio,
                                            palette = VeloDS.sections.tools,
                                            modifier = Modifier.weight(1f).testTag("library_cat_audio"),
                                            isArabic = isArLib,
                                            onClick = { viewModel.onMediaTypeChange(com.mediaarchiver.ui.viewmodel.LibraryMediaType.AUDIO) }
                                        )
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)) {
                                        LibraryFolderCard(
                                            title = if (isArLib) "صور" else "Images",
                                            count = imageCount,
                                            icon = VeloIcons.Image,
                                            palette = VeloDS.sections.browser.copy(
                                                gradientStart = androidx.compose.ui.graphics.Color(0xFF0891B2),
                                                gradientEnd = androidx.compose.ui.graphics.Color(0xFF22D3EE)
                                            ),
                                            modifier = Modifier.weight(1f).testTag("library_cat_image"),
                                            isArabic = isArLib,
                                            onClick = { viewModel.onMediaTypeChange(com.mediaarchiver.ui.viewmodel.LibraryMediaType.IMAGE) }
                                        )
                                        LibraryFolderCard(
                                            title = if (isArLib) "ملفات PDF" else "PDF",
                                            count = pdfCount,
                                            icon = VeloIcons.Notes,
                                            palette = VeloDS.sections.library.copy(
                                                primary = androidx.compose.ui.graphics.Color(0xFFEF4444),
                                                gradientStart = androidx.compose.ui.graphics.Color(0xFFDC2626),
                                                gradientEnd = androidx.compose.ui.graphics.Color(0xFFF87171)
                                            ),
                                            modifier = Modifier.weight(1f).testTag("library_cat_pdf"),
                                            isArabic = isArLib,
                                            onClick = { viewModel.onMediaTypeChange(com.mediaarchiver.ui.viewmodel.LibraryMediaType.PDF) }
                                        )
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)) {
                                        LibraryFolderCard(
                                            title = if (isArLib) "ملفات ZIP" else "ZIP",
                                            count = zipCount,
                                            icon = VeloIcons.Storage,
                                            palette = VeloDS.sections.tools.copy(
                                                primary = androidx.compose.ui.graphics.Color(0xFFF59E0B),
                                                gradientStart = androidx.compose.ui.graphics.Color(0xFFD97706),
                                                gradientEnd = androidx.compose.ui.graphics.Color(0xFFFBBF24)
                                            ),
                                            modifier = Modifier.weight(1f).testTag("library_cat_zip"),
                                            isArabic = isArLib,
                                            onClick = { viewModel.onMediaTypeChange(com.mediaarchiver.ui.viewmodel.LibraryMediaType.ZIP) }
                                        )
                                        LibraryFolderCard(
                                        title = if (isArLib) "أخرى" else "Other",
                                        count = otherCount,
                                        icon = VeloIcons.Folder,
                                        palette = VeloDS.sections.settings.copy(
                                            primary = androidx.compose.ui.graphics.Color(0xFF10B981),
                                            gradientStart = androidx.compose.ui.graphics.Color(0xFF059669),
                                            gradientEnd = androidx.compose.ui.graphics.Color(0xFF34D399)
                                        ),
                                        modifier = Modifier.weight(1f).testTag("library_cat_other"),
                                        isArabic = isArLib,
                                        onClick = { viewModel.onMediaTypeChange(com.mediaarchiver.ui.viewmodel.LibraryMediaType.OTHER) }
                                    )
                                    }
                                }
                            } else {
                            // Collapsed-by-default logical Quick Filters, Grouping & Smart Searches Drawer
                            AnimatedVisibility(
                                visible = showQuickFilters,
                                enter = fadeIn(VeloMotion.shortTween(reduceMotion)) +
                                    expandVertically(VeloMotion.shortTween(reduceMotion)),
                                exit = fadeOut(VeloMotion.shortTween(reduceMotion)) +
                                    shrinkVertically(VeloMotion.shortTween(reduceMotion))
                            ) {
                                VeloBentoCard(
                                    tone = VeloCardTone.Default,
                                    contentPadding = PaddingValues(VeloSpacing.sm),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)) {
                                        Text(
                                            text = str(R.string.filter_section_type),
                                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textSecondary
                                        )
                                        @OptIn(ExperimentalLayoutApi::class)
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
                                                    onClick = { selectStatusFilter(item) },
                                                    modifier = Modifier.testTag("library_filter_${item.name.lowercase()}")
                                                )
                                            }
                                            VeloChip(
                                                label = str(R.string.filter_favorites),
                                                selected = filterState.favoriteOnly,
                                                leadingIcon = VeloIcons.Favorite,
                                                onClick = { viewModel.onFavoriteOnlyChange(!filterState.favoriteOnly) },
                                                modifier = Modifier.testTag("library_filter_favorites")
                                            )
                                        }

                                        Text(
                                            text = str(R.string.library_grouping_title),
                                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textSecondary
                                        )
                                        LibraryGroupingRow(
                                            selected = grouping,
                                            onSelect = viewModel::setGrouping
                                        )

                                        if (smartSearches.isNotEmpty() || query.isNotBlank() || hasActiveFilters) {
                                            Text(
                                                text = str(R.string.library_smart_searches),
                                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                                color = colors.textSecondary
                                            )
                                            @OptIn(ExperimentalLayoutApi::class)
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                                                verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                                            ) {
                                                smartSearches.forEach { saved ->
                                                    SmartSearchQuickChip(
                                                        label = saved.name,
                                                        onClick = { viewModel.applySmartSearch(saved) },
                                                        onLongPress = {
                                                            viewModel.deleteSmartSearch(saved.id)
                                                            onShowMessage(smartSearchRemovedMsg)
                                                        },
                                                        modifier = Modifier.testTag("smart_search_${saved.id}")
                                                    )
                                                }
                                                if (query.isNotBlank() || filterState.activeFilterCount > 0) {
                                                    VeloChip(
                                                        label = str(R.string.smart_search_save_chip),
                                                        selected = false,
                                                        leadingIcon = VeloIcons.Bookmark,
                                                        onClick = { showSaveSmartSearchDialog = true },
                                                        modifier = Modifier.testTag("library_save_smart_search")
                                                    )
                                                }
                                                if (hasActiveFilters) {
                                                    VeloChip(
                                                        label = str(R.string.filter_reset_all),
                                                        selected = false,
                                                        leadingIcon = VeloIcons.Reset,
                                                        onClick = {
                                                            viewModel.resetFilters()
                                                            viewModel.setGrouping(com.mediaarchiver.ui.viewmodel.LibraryGrouping.NONE)
                                                        },
                                                        modifier = Modifier.testTag("library_reset_filters_quick")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Compact active summary bar only when filters/search are active and drawer is closed
                            if (!showQuickFilters && (query.isNotBlank() || hasActiveFilters)) {
                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                                ) {
                                    if (filterState.activeFilterCount > 0) {
                                        VeloChip(
                                            label = str(R.string.library_active_filters_fmt, filterState.activeFilterCount),
                                            selected = true,
                                            leadingIcon = VeloIcons.Tune,
                                            onClick = { showFiltersSheet = true }
                                        )
                                    }
                                    VeloChip(
                                        label = str(R.string.smart_search_save_chip),
                                        selected = false,
                                        leadingIcon = VeloIcons.Bookmark,
                                        onClick = { showSaveSmartSearchDialog = true }
                                    )
                                    VeloChip(
                                        label = str(R.string.filter_reset_all),
                                        selected = false,
                                        leadingIcon = VeloIcons.Reset,
                                        onClick = {
                                            viewModel.resetFilters()
                                            viewModel.setGrouping(com.mediaarchiver.ui.viewmodel.LibraryGrouping.NONE)
                                        }
                                    )
                                }
                            }

                            val currentRenameUndo = lastRenameOutcome
                            if (currentRenameUndo != null) {
                                VeloBentoCard(
                                    tone = VeloCardTone.Elevated,
                                    neonColor = VeloDS.sections.library.primary,
                                    contentPadding = PaddingValues(horizontal = VeloSpacing.sm, vertical = 6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("library_rename_undo_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = str(R.string.rename_undo_banner_fmt, currentRenameUndo.newTitle),
                                            style = VeloDS.type.caption,
                                            color = colors.textPrimary,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            VeloButton(
                                                text = str(R.string.action_undo),
                                                variant = VeloButtonVariant.Secondary,
                                                onClick = { viewModel.undoLastRename() },
                                                modifier = Modifier.testTag("library_rename_undo_btn")
                                            )
                                            VeloIconButton(
                                                icon = VeloIcons.Close,
                                                contentDescription = str(R.string.action_close),
                                                onClick = viewModel::dismissRenameUndo
                                            )
                                        }
                                    }
                                }
                            } else if (lastTrashedIds.isNotEmpty()) {
                                VeloBentoCard(
                                    tone = VeloCardTone.Elevated,
                                    neonColor = colors.warning,
                                    contentPadding = PaddingValues(horizontal = VeloSpacing.sm, vertical = 6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("library_trash_undo_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = str(R.string.trash_undo_banner_fmt, lastTrashedIds.size),
                                            style = VeloDS.type.caption,
                                            color = colors.textPrimary,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            VeloButton(
                                                text = str(R.string.action_undo),
                                                variant = VeloButtonVariant.Secondary,
                                                onClick = {
                                                    viewModel.restoreFromTrashByIds(lastTrashedIds)
                                                    lastTrashedIds = emptyList()
                                                    onShowMessage(trashRestoredToast)
                                                },
                                                modifier = Modifier.testTag("library_trash_undo_btn")
                                            )
                                            VeloIconButton(
                                                icon = VeloIcons.Close,
                                                contentDescription = str(R.string.action_close),
                                                onClick = { lastTrashedIds = emptyList() }
                                            )
                                        }
                                    }
                                }
                            }

                            // Library Content (Empty / List / Adaptive Grid)
                            if (tasks.isEmpty()) {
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
                                        VeloAssetSlots.EmptyLibrary(
                                            size = 64.dp,
                                            tint = VeloDS.sections.library.primary
                                        )
                                        VeloEmptyState(
                                            icon = VeloIcons.Library,
                                            title = str(R.string.library_empty_title),
                                            subtitle = str(R.string.library_empty_subtitle)
                                        )
                                    }
                                }
                            } else if (layoutMode == LibraryLayoutMode.LIST) {
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm),
                                    contentPadding = PaddingValues(bottom = 112.dp)
                                ) {
                                    sections.forEach { section ->
                                        if (section.dateBucket != null || section.customLabel.isNotBlank()) {
                                            item(key = "header_${section.key}") {
                                                SectionHeaderText(section = section)
                                            }
                                        }
                                        items(section.items, key = { it.id }) { task ->
                                            val itemTags = remember(task.id, taskTagsMap, tagById) {
                                                taskTagsMap[task.id].orEmpty().mapNotNull { tagById[it] }
                                            }
                                            LibraryTaskBentoCard(
                                                task = task,
                                                taskTags = itemTags,
                                                animatedVisibilityScope = this@AnimatedContent,
                                                selected = task.id in selectedIds,
                                                selectionMode = selectionMode,
                                                onTap = { viewModel.openDetail(task.id) },
                                                onLongPress = { viewModel.toggleSelection(task.id) },
                                                onToggleFavorite = { viewModel.toggleFavorite(task) },
                                                onPlay = { playItem(task, task.isAudioOnly) },
                                                onCopyLink = {
                                                    clipboard.setText(AnnotatedString(task.url))
                                                    onShowMessage(copiedMsg)
                                                },
                                                onRedownload = {
                                                    viewModel.redownloadTask(task)
                                                    onShowMessage(redownloadMsg)
                                                },
                                                onRenameRequest = { renameTarget = task },
                                                onDeleteRequest = { deleteTarget = task }
                                            )
                                        }
                                    }
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 164.dp),
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm),
                                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm),
                                    contentPadding = PaddingValues(bottom = 112.dp)
                                ) {
                                    sections.forEach { section ->
                                        if (section.dateBucket != null || section.customLabel.isNotBlank()) {
                                            item(
                                                key = "header_${section.key}",
                                                span = { GridItemSpan(maxLineSpan) }
                                            ) {
                                                SectionHeaderText(section = section)
                                            }
                                        }
                                        items(section.items, key = { it.id }) { task ->
                                            val itemTags = remember(task.id, taskTagsMap, tagById) {
                                                taskTagsMap[task.id].orEmpty().mapNotNull { tagById[it] }
                                            }
                                            LibraryGridBentoCard(
                                                task = task,
                                                taskTags = itemTags,
                                                animatedVisibilityScope = this@AnimatedContent,
                                                selected = task.id in selectedIds,
                                                selectionMode = selectionMode,
                                                onTap = { viewModel.openDetail(task.id) },
                                                onLongPress = { viewModel.toggleSelection(task.id) },
                                                onPlay = { playItem(task, task.isAudioOnly) }
                                            )
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
        }

        // VeloDS Overlays
        LibraryFiltersSheet(
            visible = showFiltersSheet,
            filterState = filterState,
            availablePlatforms = availablePlatforms,
            collections = collections,
            tags = tags,
            onDismiss = { showFiltersSheet = false },
            onStatusChange = ::selectStatusFilter,
            onPlaylistOnlyChange = viewModel::onPlaylistOnlyChange,
            onFavoriteOnlyChange = viewModel::onFavoriteOnlyChange,
            onCollectionChange = viewModel::onCollectionFilterChange,
            onTagChange = viewModel::onTagFilterChange,
            onOpenOrgManager = {
                showFiltersSheet = false
                showManageOrgSheet = true
            },
            onPlatformChange = viewModel::onPlatformFilterChange,
            onDatePresetChange = viewModel::onDatePresetChange,
            onCustomDateAmountChange = viewModel::onCustomDateAmountChange,
            onCustomDateUnitChange = viewModel::onCustomDateUnitChange,
            showType = !inCategoryPage,
            onTypeChange = viewModel::onMediaTypeChange,
            onReset = viewModel::resetFilters
        )

        LibraryManageOrgSheet(
            visible = showManageOrgSheet,
            collections = collections,
            tags = tags,
            onCreateCollection = viewModel::createCollection,
            onDeleteCollection = viewModel::deleteCollection,
            onCreateTag = viewModel::createTag,
            onDeleteTag = viewModel::deleteTag,
            onDismiss = { showManageOrgSheet = false }
        )

        SaveSmartSearchDialog(
            visible = showSaveSmartSearchDialog,
            onSave = { name ->
                viewModel.saveCurrentAsSmartSearch(name)
                onShowMessage(smartSearchSavedMsg)
            },
            onDismiss = { showSaveSmartSearchDialog = false }
        )

        VaultStorageStatsSheet(
            visible = showVaultStatsSheet,
            report = vaultHealth,
            isScanning = isScanningHealth,
            duplicateGroups = duplicateGroups,
            onCleanDuplicateGroup = { group ->
                viewModel.cleanDuplicateGroup(group) { count ->
                    onShowMessage(String.format(cleanedToastFmt, count))
                }
            },
            onRefresh = viewModel::refreshVaultHealth,
            onCleanMissing = {
                viewModel.cleanMissingFiles { count ->
                    onShowMessage(String.format(cleanedToastFmt, count))
                }
            },
            onCleanDuplicates = {
                viewModel.cleanDuplicateRecords { count ->
                    onShowMessage(String.format(cleanedToastFmt, count))
                }
            },
            onClearTempCache = {
                viewModel.clearTempCache { freed ->
                    onShowMessage(String.format(cacheClearedFmt, com.mediaarchiver.engine.formatBytes(freed)))
                }
            },
            onDismiss = { showVaultStatsSheet = false }
        )

        TrashBinSheet(
            visible = showTrashSheet,
            tasks = trashTasks,
            retentionDays = trashRetentionDays,
            onRestore = { task ->
                viewModel.restoreFromTrash(task.id)
                onShowMessage(trashRestoredToast)
            },
            onDeletePermanently = { task ->
                viewModel.permanentlyDeleteTrashItem(task, deleteMediaFile = true)
            },
            onEmptyTrash = {
                viewModel.emptyTrash { count ->
                    onShowMessage(String.format(trashEmptiedFmt, count))
                }
            },
            onDismiss = { showTrashSheet = false }
        )

        val currentRenameTarget = renameTarget
        RenameTaskDialog(
            visible = currentRenameTarget != null,
            initialTitle = currentRenameTarget?.title ?: "",
            onConfirm = { newBaseName ->
                currentRenameTarget?.let { target ->
                    viewModel.renameTask(target, newBaseName) { res ->
                        onShowMessage(if (res.isSuccess) renamedToast else renameFailedToast)
                    }
                }
            },
            onDismiss = { renameTarget = null }
        )

        val selectedBulkTasks = remember(showBulkRenameSheet, selectedIds, tasks) {
            if (showBulkRenameSheet) tasks.filter { it.id in selectedIds } else emptyList()
        }
        BulkRenameSheet(
            visible = showBulkRenameSheet && selectedBulkTasks.isNotEmpty(),
            tasks = selectedBulkTasks,
            onPreview = { rule -> viewModel.previewBulkRename(selectedBulkTasks, rule) },
            onApply = { rule ->
                showBulkRenameSheet = false
                viewModel.applyBulkRename(selectedBulkTasks, rule) { count ->
                    onShowMessage(String.format(bulkRenamedToastFmt, count))
                }
            },
            onDismiss = { showBulkRenameSheet = false }
        )

        SubscriptionsSheet(
            visible = showSubscriptionsSheet,
            subscriptions = subscriptions,
            onCreate = viewModel::createSubscription,
            onToggleEnabled = viewModel::toggleSubscriptionEnabled,
            onToggleAutoDownload = viewModel::toggleSubscriptionAutoDownload,
            onDelete = viewModel::deleteSubscription,
            onCheckNow = {
                viewModel.checkSubscriptionsNow()
                onShowMessage(subCheckingMsg)
            },
            onDismiss = { showSubscriptionsSheet = false }
        )

        VeloDialog(
            visible = showClearAllDialog,
            onDismiss = { showClearAllDialog = false },
            title = str(R.string.library_clear_confirm_title),
            confirmLabel = str(R.string.library_clear_all),
            dismissLabel = str(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                viewModel.clearAllHistory()
                showClearAllDialog = false
            }
        ) {
            Text(
                text = str(R.string.library_clear_confirm_body),
                style = VeloDS.type.body,
                color = colors.textSecondary
            )
        }

        val isArabicVault = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
        var vaultPinErr by remember(showVaultPinPrompt) { mutableStateOf<String?>(null) }
        VeloDialog(
            visible = showVaultPinPrompt,
            onDismiss = {
                showVaultPinPrompt = false
                vaultPinEntry = ""
                vaultPinErr = null
            },
            title = if (isArabicVault) "رمز فتح الخزنة السرية" else "Secret Vault PIN",
            confirmLabel = if (isArabicVault) "فتح" else "Unlock",
            dismissLabel = str(R.string.action_cancel),
            onConfirm = {
                val remMs = VeloSecurePrefs.vaultLockRemainingMs(context)
                if (remMs > 0L) {
                    val secs = ((remMs + 999L) / 1000L).toInt()
                    val msg = if (isArabicVault) "محاولات خاطئة كثيرة. انتظر $secs ثانية" else "Too many wrong PINs. Wait ${secs}s"
                    vaultPinErr = msg
                    onShowMessage(msg)
                    return@VeloDialog
                }
                val outcome = VeloSecurePrefs.verifyVaultPin(context, vaultPinEntry)
                if (outcome == VaultPinUnlockOutcome.INVALID_PIN) VeloSecurePrefs.noteVaultFail(context)
                else VeloSecurePrefs.clearVaultFails(context)
                when (outcome) {
                    VaultPinUnlockOutcome.REAL_VAULT -> {
                        viewModel.setDecoyVaultMode(false)
                        viewModel.setPrivateVaultUnlocked(true)
                        viewModel.onFilterChange(LibraryFilter.PRIVATE_VAULT)
                        showVaultPinPrompt = false
                        vaultPinEntry = ""
                        vaultPinErr = null
                    }
                    VaultPinUnlockOutcome.DECOY_EMPTY_VAULT -> {
                        viewModel.setDecoyVaultMode(true)
                        viewModel.setPrivateVaultUnlocked(true)
                        viewModel.onFilterChange(LibraryFilter.PRIVATE_VAULT)
                        showVaultPinPrompt = false
                        vaultPinEntry = ""
                        vaultPinErr = null
                    }
                    VaultPinUnlockOutcome.INVALID_PIN -> {
                        val afterLock = VeloSecurePrefs.vaultLockRemainingMs(context)
                        val msg = if (afterLock > 0L) {
                            val secs = ((afterLock + 999L) / 1000L).toInt()
                            if (isArabicVault) "محاولات خاطئة كثيرة. انتظر $secs ثانية" else "Too many wrong PINs. Wait ${secs}s"
                        } else {
                            val left = VeloSecurePrefs.vaultAttemptsLeftBeforeLock(context)
                            if (isArabicVault) "الرمز غير صحيح • متبقي $left محاولات" else "Incorrect PIN • $left tries left"
                        }
                        vaultPinErr = msg
                        vaultPinEntry = ""
                        onShowMessage(msg)
                    }
                    VaultPinUnlockOutcome.NOT_CONFIGURED -> {
                        onShowMessage(if (isArabicVault) "أنشئ رمز PIN من الخزنة السرية أولاً" else "Create a PIN in Secret Vault first")
                        showVaultPinPrompt = false
                        vaultPinEntry = ""
                        vaultPinErr = null
                    }
                }
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VeloTextField(
                    value = vaultPinEntry,
                    onValueChange = {
                        vaultPinEntry = it.filter(Char::isDigit).take(8)
                        vaultPinErr = null
                    },
                    placeholder = if (isArabicVault) "أدخل رمز PIN" else "Enter PIN",
                    numeric = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_unlock_pin_input")
                )
                if (!vaultPinErr.isNullOrBlank()) {
                    Text(
                        text = vaultPinErr!!,
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.danger
                    )
                }
            }
        }

        val currentDeleteTarget = deleteTarget
        LibraryDeleteSheet(
            visible = currentDeleteTarget != null,
            title = currentDeleteTarget?.title ?: "",
            hasMediaFiles = !currentDeleteTarget?.outputUri.isNullOrBlank(),
            onDeleteWithFiles = {
                currentDeleteTarget?.let { viewModel.deleteItem(it, deleteMediaFile = true) }
                deleteTarget = null
            },
            onDeleteHistoryOnly = {
                currentDeleteTarget?.let { target ->
                    viewModel.moveTaskToTrash(target)
                    lastTrashedIds = listOf(target.id)
                    onShowMessage(trashMovedToast)
                }
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )

        LibraryDeleteSheet(
            visible = showMultiDeleteSheet && selectionMode,
            title = str(R.string.library_selected_count, selectedIds.size),
            hasMediaFiles = tasks.any { it.id in selectedIds && !it.outputUri.isNullOrBlank() },
            onDeleteWithFiles = {
                viewModel.deleteSelected(deleteMediaFiles = true)
                showMultiDeleteSheet = false
            },
            onDeleteHistoryOnly = {
                val moved = viewModel.moveSelectedToTrash()
                if (moved.isNotEmpty()) {
                    lastTrashedIds = moved
                    onShowMessage(trashMovedToast)
                }
                showMultiDeleteSheet = false
            },
            onDismiss = { showMultiDeleteSheet = false }
        )
    }
}

private tailrec fun Context.findLibraryFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findLibraryFragmentActivity()
    else -> null
}

@Composable
private fun SectionHeaderText(section: LibrarySection) {
    val colors = VeloDS.colors
    val label = when (section.dateBucket) {
        DateGroupBucket.TODAY -> str(R.string.library_group_today)
        DateGroupBucket.YESTERDAY -> str(R.string.library_group_yesterday)
        DateGroupBucket.THIS_WEEK -> str(R.string.library_group_week)
        DateGroupBucket.OLDER -> str(R.string.library_group_older)
        null -> section.customLabel
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
            color = VeloDS.sections.library.primary
        )
        Text(
            text = section.items.size.toString(),
            style = VeloDS.type.monoTabular,
            color = colors.textMuted
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SmartSearchQuickChip(
    label: String,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = com.mediaarchiver.ui.designsystem.rememberVeloHaptics()
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressOffsetY by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (pressed && !reduceMotion) 2.dp else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "smart_search_chip_y"
    )
    val chipAccent = VeloDS.sections.library.primary
    val chipLip = com.mediaarchiver.ui.designsystem.veloLipColor(chipAccent, colors.isDark)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(VeloRadii.pill))
            .background(chipLip)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.tick()
                    onClick()
                },
                onLongClick = {
                    haptics.warning()
                    onLongPress()
                }
            )
            .padding(bottom = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .offset(y = pressOffsetY)
                .heightIn(min = 38.dp)
                .clip(RoundedCornerShape(VeloRadii.pill))
                .background(VeloDS.sections.library.soft(colors.isDark))
                .border(1.5.dp, chipAccent.copy(alpha = 0.55f), RoundedCornerShape(VeloRadii.pill))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = VeloIcons.Bookmark,
                contentDescription = null,
                tint = chipAccent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                color = chipAccent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LibraryFolderCard(
    title: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: com.mediaarchiver.ui.designsystem.VeloSectionPalette,
    modifier: Modifier = Modifier,
    isArabic: Boolean = false,
    onClick: () -> Unit = {}
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = com.mediaarchiver.ui.designsystem.rememberVeloHaptics()
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressOffset by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (pressed) 3.dp else 0.dp,
        animationSpec = com.mediaarchiver.ui.designsystem.VeloMotion.bouncySpring(reduceMotion),
        label = "folder_card_press"
    )
    val lipHeight = 3.dp
    val cardShape = RoundedCornerShape(20.dp)
    val lipColor = colors.hairline.copy(alpha = if (colors.isDark) 0.9f else 0.95f)
    val iconLip = com.mediaarchiver.ui.designsystem.veloLipColor(palette.primary, colors.isDark)

    Box(
        modifier = modifier
            .height(82.dp)
            .clip(cardShape)
            .background(lipColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = androidx.compose.ui.semantics.Role.Button
            ) {
                haptics.tap()
                onClick()
            }
            .padding(bottom = lipHeight)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .offset(y = pressOffset)
                .clip(cardShape)
                .background(colors.surface)
                .border(1.5.dp, colors.hairline, cardShape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 46.dp, height = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconLip)
                    .padding(bottom = 2.5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(13.dp))
                        .background(palette.gradient()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = title, style = VeloDS.type.title, color = colors.textPrimary, maxLines = 2)
                Text(
                    text = if (isArabic) "$count ملف" else "$count files",
                    style = VeloDS.type.caption,
                    color = colors.textSecondary,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun LibraryQuickIconTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: androidx.compose.ui.graphics.Color,
    testTag: String,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = com.mediaarchiver.ui.designsystem.rememberVeloHaptics()
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressOffset by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (pressed && !reduceMotion) 2.5.dp else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "lib_quick_tile_y"
    )
    val shape = RoundedCornerShape(16.dp)
    val lip = colors.hairline.copy(alpha = if (colors.isDark) 0.9f else 0.95f)
    Box(
        modifier = modifier
            .height(80.dp)
            .clip(shape)
            .background(lip)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = androidx.compose.ui.semantics.Role.Button
            ) {
                haptics.tap()
                onClick()
            }
            .padding(bottom = 3.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(y = pressOffset)
                .clip(shape)
                .background(colors.surface)
                .border(1.5.dp, colors.hairline, shape)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
            ) {
                com.mediaarchiver.ui.designsystem.VeloSectionIconBadge(
                    icon = icon,
                    color = accentColor,
                    size = 32.dp,
                    iconSize = 17.dp,
                    cornerRadius = 10.dp,
                    idlePhaseSeed = testTag
                )
                Text(
                    text = label,
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold, lineHeight = 1.25.em),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(accentColor)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badgeCount.coerceAtMost(99).toString(),
                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.ExtraBold),
                        color = androidx.compose.ui.graphics.Color.White
                    )
                }
            }
        }
    }
}
