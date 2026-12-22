package com.mediaarchiver.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediaarchiver.data.db.CollectionEntity
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.SmartSearchEntity
import com.mediaarchiver.data.db.SubscriptionEntity
import com.mediaarchiver.data.db.TagEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.di.VeloAppContainer
import com.mediaarchiver.domain.VaultHealthReport
import com.mediaarchiver.engine.Downloader
import com.mediaarchiver.engine.detectPlatform
import com.mediaarchiver.worker.SubscriptionWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

enum class LibraryFilter {
    ALL,
    COMPLETED,
    FAILED,
    VIDEO,
    AUDIO,
    CLIPPED,
    PRIVATE_VAULT
}

enum class DateFilterPreset {
    ALL,
    LAST_24H,
    LAST_7D,
    LAST_30D,
    LAST_YEAR,
    CUSTOM
}

enum class DateUnit {
    DAYS,
    MONTHS,
    YEARS
}

enum class LibrarySort {
    NEWEST,
    OLDEST,
    LARGEST,
    TITLE
}

enum class LibraryLayoutMode {
    LIST,
    GRID
}

enum class LibraryGrouping {
    NONE,
    DATE,
    PLATFORM,
    CHANNEL
}

enum class DateGroupBucket {
    TODAY,
    YESTERDAY,
    THIS_WEEK,
    OLDER
}

data class LibrarySection(
    val key: String,
    val dateBucket: DateGroupBucket? = null,
    val customLabel: String = "",
    val items: List<DownloadTaskEntity>
)

enum class LibraryMediaType { ALL, VIDEO, AUDIO, IMAGE, PDF, ZIP, OTHER }

fun classifyLibraryCategory(task: DownloadTaskEntity): LibraryMediaType {
    val mime = task.mimeType.lowercase()
    val fmt = task.targetFormat.lowercase().trimStart('.')
    val ext = task.title.substringAfterLast('.', "").lowercase()
    val displayExt = task.displayPath.substringAfterLast('.', "").lowercase()
    val allExts = setOf(fmt, ext, displayExt)
    val audio = !mime.startsWith("video/") && (mime.startsWith("audio/") || task.isAudioOnly ||
        allExts.any { it in setOf("mp3", "m4a", "aac", "opus", "flac", "ogg", "wav") })
    return when {
        audio -> LibraryMediaType.AUDIO
        mime.startsWith("video/") ||
            (!task.isAudioOnly && (allExts.any { it in setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "ts", "flv", "3gp") } || (mime.isBlank() && fmt.isBlank()))) ->
            LibraryMediaType.VIDEO
        mime.startsWith("image/") ||
            allExts.any { it in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "svg") } ->
            LibraryMediaType.IMAGE
        mime == "application/pdf" || allExts.any { it == "pdf" } ->
            LibraryMediaType.PDF
        mime in setOf(
            "application/zip",
            "application/x-zip-compressed",
            "application/x-rar-compressed",
            "application/vnd.rar",
            "application/x-7z-compressed",
            "application/x-tar",
            "application/gzip"
        ) || allExts.any { it in setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz") } ->
            LibraryMediaType.ZIP
        else -> LibraryMediaType.OTHER
    }
}

data class LibraryFilterState(
    val statusFilter: LibraryFilter = LibraryFilter.ALL,
    val mediaType: LibraryMediaType = LibraryMediaType.ALL,
    val selectedPlatform: String? = null,
    val playlistOnly: Boolean = false,
    val favoriteOnly: Boolean = false,
    val selectedCollectionId: Long? = null,
    val selectedTagId: Long? = null,
    val datePreset: DateFilterPreset = DateFilterPreset.ALL,
    val customDateAmount: Int = 7,
    val customDateUnit: DateUnit = DateUnit.DAYS,
    val sort: LibrarySort = LibrarySort.NEWEST
) {
    val activeFilterCount: Int
        get() = listOf(
            statusFilter != LibraryFilter.ALL,
            mediaType != LibraryMediaType.ALL,
            selectedPlatform != null,
            playlistOnly,
            favoriteOnly,
            selectedCollectionId != null,
            selectedTagId != null,
            datePreset != DateFilterPreset.ALL,
            sort != LibrarySort.NEWEST
        ).count { it }

    /** Filters that narrow the results (type page and sort order excluded). */
    val narrowCount: Int
        get() = activeFilterCount - listOf(mediaType != LibraryMediaType.ALL, sort != LibrarySort.NEWEST).count { it }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val container = VeloAppContainer.from(application)

    init {
        com.mediaarchiver.security.VaultStore.wipePlayCache(application)
    }
    private val repository = container.downloadRepository
    private val archiveRepo = container.archiveRepository
    private val settingsStore = container.settingsStore
    private val searchUseCase = container.searchLibraryUseCase
    private val maintenanceUseCase = container.vaultMaintenanceUseCase

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterState = MutableStateFlow(LibraryFilterState())
    val filterState: StateFlow<LibraryFilterState> = _filterState.asStateFlow()

    private val _layoutMode = MutableStateFlow(LibraryLayoutMode.LIST)
    val layoutMode: StateFlow<LibraryLayoutMode> = _layoutMode.asStateFlow()

    private val _grouping = MutableStateFlow(LibraryGrouping.NONE)
    val grouping: StateFlow<LibraryGrouping> = _grouping.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _detailTaskId = MutableStateFlow<Long?>(null)
    val detailTaskId: StateFlow<Long?> = _detailTaskId.asStateFlow()

    private val _vaultHealth = MutableStateFlow(VaultHealthReport())
    val vaultHealth: StateFlow<VaultHealthReport> = _vaultHealth.asStateFlow()

    private val _isScanningHealth = MutableStateFlow(false)
    val isScanningHealth: StateFlow<Boolean> = _isScanningHealth.asStateFlow()

    private val _privateVaultUnlocked = MutableStateFlow(false)
    val privateVaultUnlocked: StateFlow<Boolean> = _privateVaultUnlocked.asStateFlow()

    private val _decoyVaultMode = MutableStateFlow(false)
    val decoyVaultMode: StateFlow<Boolean> = _decoyVaultMode.asStateFlow()

    private val _lastRenameOutcome = MutableStateFlow<com.mediaarchiver.domain.SingleRenameOutcome?>(null)
    val lastRenameOutcome: StateFlow<com.mediaarchiver.domain.SingleRenameOutcome?> = _lastRenameOutcome.asStateFlow()

    private val _duplicateGroups = MutableStateFlow<List<List<DownloadTaskEntity>>>(emptyList())
    val duplicateGroups: StateFlow<List<List<DownloadTaskEntity>>> = _duplicateGroups.asStateFlow()

    val trashTasks: StateFlow<List<DownloadTaskEntity>> = repository.trashTasks.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val trashRetentionDays: StateFlow<Int> = settingsStore.preferences
        .map { it.trashRetentionDays.coerceIn(1, 365) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 30)

    val requireBiometricForVault: StateFlow<Boolean> = settingsStore.preferences
        .map { it.privateVaultBiometricLock }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val collections: StateFlow<List<CollectionEntity>> = archiveRepo.collections.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val tags: StateFlow<List<TagEntity>> = archiveRepo.tags.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val taskTagsMap: StateFlow<Map<Long, Set<Long>>> = archiveRepo.taskTagsMap.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyMap()
    )

    val smartSearches: StateFlow<List<SmartSearchEntity>> = archiveRepo.smartSearches.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val subscriptions: StateFlow<List<SubscriptionEntity>> = archiveRepo.subscriptions.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val availablePlatforms: StateFlow<List<String>> = archiveRepo.libraryTasks
        .map { tasks ->
            tasks.map { it.platform.ifBlank { detectPlatform(it.url) } }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    // Backed by SQLite FTS4 for natural text queries and full scan fallback for raw URL substrings
    private val ftsCandidateTasks = _searchQuery.flatMapLatest { q ->
        val trimmed = q.trim()
        val looksLikeRawUrl = trimmed.contains("://") || trimmed.contains("=") || trimmed.contains("/")
        if (trimmed.isEmpty() || looksLikeRawUrl) {
            archiveRepo.libraryTasks
        } else {
            archiveRepo.searchLibraryFts(trimmed)
        }
    }

    val allPublicLibraryTasks: StateFlow<List<DownloadTaskEntity>> = archiveRepo.libraryTasks
        .map { tasks -> tasks.filter { !it.isPrivateVault } }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    val vaultTasks: StateFlow<List<DownloadTaskEntity>> = combine(
        archiveRepo.libraryTasks,
        _decoyVaultMode
    ) { tasks, decoy ->
        if (decoy) emptyList() else tasks.filter { it.isPrivateVault }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val filteredTasks: StateFlow<List<DownloadTaskEntity>> = combine(
        ftsCandidateTasks,
        taskTagsMap,
        _searchQuery,
        _filterState,
        _decoyVaultMode
    ) { tasks, tagMap, query, filters, decoyMode ->
        if (filters.statusFilter == LibraryFilter.PRIVATE_VAULT && decoyMode) {
            emptyList()
        } else {
            searchUseCase.filterAndSort(tasks, tagMap, query, filters).filter { task ->
                when (filters.mediaType) {
                    LibraryMediaType.ALL -> true
                    else -> classifyLibraryCategory(task) == filters.mediaType
                }
            }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val groupedSections: StateFlow<List<LibrarySection>> = combine(
        filteredTasks,
        _grouping
    ) { tasks, groupMode ->
        if (tasks.isEmpty()) return@combine emptyList()
        when (groupMode) {
            LibraryGrouping.NONE -> listOf(
                LibrarySection(key = "all", items = tasks)
            )
            LibraryGrouping.DATE -> {
                val startOfToday = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val startOfYesterday = startOfToday - 86_400_000L
                val startOfWeek = startOfToday - 6 * 86_400_000L

                tasks.groupBy { task ->
                    val ts = if (task.completedAt > 0L) task.completedAt else task.createdAt
                    when {
                        ts >= startOfToday -> DateGroupBucket.TODAY
                        ts >= startOfYesterday -> DateGroupBucket.YESTERDAY
                        ts >= startOfWeek -> DateGroupBucket.THIS_WEEK
                        else -> DateGroupBucket.OLDER
                    }
                }.entries
                    .sortedBy { it.key.ordinal }
                    .map { (bucket, items) ->
                        LibrarySection(
                            key = "date_${bucket.name}",
                            dateBucket = bucket,
                            items = items
                        )
                    }
            }
            LibraryGrouping.PLATFORM -> {
                tasks.groupBy { it.platform.ifBlank { detectPlatform(it.url) } }
                    .entries
                    .sortedByDescending { it.value.size }
                    .map { (platform, items) ->
                        LibrarySection(
                            key = "platform_$platform",
                            customLabel = platform,
                            items = items
                        )
                    }
            }
            LibraryGrouping.CHANNEL -> {
                tasks.groupBy { it.channelName.ifBlank { it.platform.ifBlank { detectPlatform(it.url) } } }
                    .entries
                    .sortedByDescending { it.value.size }
                    .map { (channel, items) ->
                        LibrarySection(
                            key = "channel_$channel",
                            customLabel = channel,
                            items = items
                        )
                    }
            }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val detailTask: StateFlow<DownloadTaskEntity?> = combine(
        archiveRepo.libraryTasks,
        _detailTaskId
    ) { tasks, targetId ->
        if (targetId == null) null else tasks.firstOrNull { it.id == targetId }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onMediaTypeChange(type: LibraryMediaType) {
        _filterState.value = _filterState.value.copy(mediaType = type)
    }

    fun clearMediaType() {
        _filterState.update { it.copy(mediaType = LibraryMediaType.ALL) }
    }

    fun onFilterChange(filter: LibraryFilter) {
        _filterState.update { it.copy(statusFilter = filter) }
    }

    fun onPlatformFilterChange(platform: String?) {
        _filterState.update { it.copy(selectedPlatform = platform) }
    }

    fun onPlaylistOnlyChange(playlistOnly: Boolean) {
        _filterState.update { it.copy(playlistOnly = playlistOnly) }
    }

    fun onFavoriteOnlyChange(favoriteOnly: Boolean) {
        _filterState.update { it.copy(favoriteOnly = favoriteOnly) }
    }

    fun onCollectionFilterChange(collectionId: Long?) {
        _filterState.update { it.copy(selectedCollectionId = collectionId) }
    }

    fun onTagFilterChange(tagId: Long?) {
        _filterState.update { it.copy(selectedTagId = tagId) }
    }

    fun onDatePresetChange(preset: DateFilterPreset) {
        _filterState.update { it.copy(datePreset = preset) }
    }

    fun onCustomDateAmountChange(amount: Int) {
        _filterState.update {
            it.copy(
                datePreset = DateFilterPreset.CUSTOM,
                customDateAmount = amount.coerceIn(1, 9999)
            )
        }
    }

    fun onCustomDateUnitChange(unit: DateUnit) {
        _filterState.update {
            it.copy(
                datePreset = DateFilterPreset.CUSTOM,
                customDateUnit = unit
            )
        }
    }

    fun onSortChange(sort: LibrarySort) {
        _filterState.update { it.copy(sort = sort) }
    }

    /** Clears filters but stays on the current section. */
    fun resetFilters() {
        _filterState.update { LibraryFilterState(mediaType = it.mediaType) }
    }

    fun toggleLayoutMode() {
        _layoutMode.update {
            if (it == LibraryLayoutMode.LIST) LibraryLayoutMode.GRID else LibraryLayoutMode.LIST
        }
    }

    fun setGrouping(grouping: LibraryGrouping) {
        _grouping.value = grouping
    }

    fun toggleSelection(id: Long) {
        _selectedIds.update { current ->
            if (id in current) current - id else current + id
        }
    }

    fun selectAllVisible() {
        val visibleIds = filteredTasks.value.map { it.id }.toSet()
        _selectedIds.value = visibleIds
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun openDetail(taskId: Long) {
        _detailTaskId.value = taskId
    }

    fun closeDetail() {
        _detailTaskId.value = null
    }

    // Organization (Favorites, Notes, Collections, Tags, Smart Searches)
    fun toggleFavorite(task: DownloadTaskEntity) {
        viewModelScope.launch {
            archiveRepo.setFavorite(task.id, !task.isFavorite)
        }
    }

    fun updateNotes(taskId: Long, notes: String) {
        viewModelScope.launch {
            archiveRepo.updateNotes(taskId, notes)
        }
    }

    fun assignCollection(taskId: Long, collectionId: Long?) {
        viewModelScope.launch {
            archiveRepo.assignCollection(taskId, collectionId)
        }
    }

    fun createCollection(name: String, colorHex: Long) {
        viewModelScope.launch {
            archiveRepo.createCollection(name, colorHex)
        }
    }

    fun deleteCollection(collectionId: Long) {
        if (_filterState.value.selectedCollectionId == collectionId) {
            onCollectionFilterChange(null)
        }
        viewModelScope.launch {
            archiveRepo.deleteCollection(collectionId)
        }
    }

    fun createTag(name: String, colorHex: Long) {
        viewModelScope.launch {
            archiveRepo.createTag(name, colorHex)
        }
    }

    fun deleteTag(tagId: Long) {
        if (_filterState.value.selectedTagId == tagId) {
            onTagFilterChange(null)
        }
        viewModelScope.launch {
            archiveRepo.deleteTag(tagId)
        }
    }

    fun toggleTaskTag(taskId: Long, tagId: Long) {
        val attached = taskTagsMap.value[taskId]?.contains(tagId) == true
        viewModelScope.launch {
            archiveRepo.toggleTaskTag(taskId, tagId, attached)
        }
    }

    fun saveCurrentAsSmartSearch(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val f = _filterState.value
        val q = _searchQuery.value.trim()
        viewModelScope.launch {
            archiveRepo.saveSmartSearch(
                SmartSearchEntity(
                    name = clean,
                    query = q,
                    statusFilter = f.statusFilter.name,
                    platformFilter = f.selectedPlatform,
                    playlistOnly = f.playlistOnly,
                    favoriteOnly = f.favoriteOnly,
                    collectionId = f.selectedCollectionId
                )
            )
        }
    }

    fun applySmartSearch(search: SmartSearchEntity) {
        _searchQuery.value = search.query
        val status = runCatching { LibraryFilter.valueOf(search.statusFilter) }
            .getOrDefault(LibraryFilter.ALL)
        _filterState.value = LibraryFilterState(
            statusFilter = status,
            selectedPlatform = search.platformFilter,
            playlistOnly = search.playlistOnly,
            favoriteOnly = search.favoriteOnly,
            selectedCollectionId = search.collectionId
        )
    }

    fun deleteSmartSearch(id: Long) {
        viewModelScope.launch {
            archiveRepo.deleteSmartSearch(id)
        }
    }

    // Channel & Playlist Subscriptions
    fun createSubscription(
        title: String,
        feedUrl: String,
        autoDownload: Boolean,
        maxHeight: Int,
        keywordFilter: String,
        audioOnly: Boolean
    ) {
        val cleanUrl = com.mediaarchiver.engine.cleanUrl(feedUrl) ?: return
        val platform = detectPlatform(cleanUrl)
        viewModelScope.launch {
            archiveRepo.createSubscription(
                title = title.ifBlank { platform },
                feedUrl = cleanUrl,
                platform = platform,
                autoDownload = autoDownload,
                maxHeight = maxHeight,
                keywordFilter = keywordFilter,
                audioOnly = audioOnly
            )
        }
    }

    fun toggleSubscriptionEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { archiveRepo.toggleSubscriptionEnabled(id, enabled) }
    }

    fun toggleSubscriptionAutoDownload(id: Long, autoDownload: Boolean) {
        viewModelScope.launch { archiveRepo.toggleSubscriptionAutoDownload(id, autoDownload) }
    }

    fun deleteSubscription(id: Long) {
        viewModelScope.launch { archiveRepo.deleteSubscription(id) }
    }

    fun checkSubscriptionsNow() {
        SubscriptionWorker.runNow(getApplication())
    }

    // Vault Health & Storage Analytics
    fun refreshVaultHealth() {
        if (_isScanningHealth.value) return
        _isScanningHealth.value = true
        viewModelScope.launch {
            _vaultHealth.value = maintenanceUseCase.scanVaultHealth()
            _duplicateGroups.value = repository.findDuplicateGroups()
            _isScanningHealth.value = false
        }
    }

    fun refreshDuplicateGroups() {
        viewModelScope.launch {
            _duplicateGroups.value = repository.findDuplicateGroups()
        }
    }

    fun cleanDuplicateGroup(group: List<DownloadTaskEntity>, onDone: (Int) -> Unit) {
        if (group.size < 2) return
        val keep = group.maxWithOrNull(
            compareBy<DownloadTaskEntity> { if (!it.outputUri.isNullOrBlank()) 1 else 0 }
                .thenBy { it.fileSizeBytes }
                .thenBy { if (it.completedAt > 0L) it.completedAt else it.createdAt }
        ) ?: return
        val trashIds = group.filter { it.id != keep.id }.map { it.id }
        if (trashIds.isEmpty()) return
        viewModelScope.launch {
            repository.moveToTrashByIds(trashIds)
            _duplicateGroups.value = repository.findDuplicateGroups()
            _vaultHealth.value = maintenanceUseCase.scanVaultHealth()
            onDone(trashIds.size)
        }
    }

    fun cleanMissingFiles(onDone: (Int) -> Unit) {
        val ids = _vaultHealth.value.missingFileItems.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            maintenanceUseCase.removeRecordsByIds(ids)
            _vaultHealth.value = maintenanceUseCase.scanVaultHealth()
            _duplicateGroups.value = repository.findDuplicateGroups()
            onDone(ids.size)
        }
    }

    fun cleanDuplicateRecords(onDone: (Int) -> Unit) {
        val ids = _vaultHealth.value.duplicateItems.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            maintenanceUseCase.removeRecordsByIds(ids)
            _vaultHealth.value = maintenanceUseCase.scanVaultHealth()
            _duplicateGroups.value = repository.findDuplicateGroups()
            onDone(ids.size)
        }
    }

    fun clearTempCache(onDone: (Long) -> Unit) {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                val keepIds = container.database.downloadTaskDao().getResumableTaskIds().toSet()
                Downloader.clearTempCache(getApplication(), keepIds)
            }
            _vaultHealth.value = maintenanceUseCase.scanVaultHealth()
            onDone(freed)
        }
    }

    fun retryTask(taskId: Long) {
        viewModelScope.launch {
            repository.retryTask(taskId)
        }
    }

    fun refreshExpiredLink(taskId: Long, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = repository.refreshExpiredTaskLink(taskId)
            onResult(ok)
        }
    }

    fun retryWithLowerQuality(taskId: Long) {
        viewModelScope.launch {
            repository.retryTaskWithLowerQuality(taskId, 480)
        }
    }

    fun redownloadTask(task: DownloadTaskEntity) {
        viewModelScope.launch {
            repository.reextractAndRetryTask(task)
        }
    }

    fun redownloadSelected() {
        val ids = _selectedIds.value
        val targets = filteredTasks.value.filter { it.id in ids }
        _selectedIds.value = emptySet()
        targets.forEach { redownloadTask(it) }
    }

    fun setPrivateVaultUnlocked(unlocked: Boolean) {
        _privateVaultUnlocked.value = unlocked
        if (!unlocked) {
            _decoyVaultMode.value = false
            com.mediaarchiver.security.VaultStore.wipePlayCache(getApplication())
        } else if (!_decoyVaultMode.value) {
            encryptLegacyVaultItems()
        }
    }

    fun setDecoyVaultMode(decoy: Boolean) {
        _decoyVaultMode.value = decoy
    }

    fun togglePrivateVault(
        task: DownloadTaskEntity,
        onFail: () -> Unit = {},
        onDone: (Boolean) -> Unit = {}
    ) {
        val nextPrivate = !task.isPrivateVault
        viewModelScope.launch {
            val store = com.mediaarchiver.security.VaultStore
            val ok = if (nextPrivate) store.moveIn(getApplication(), task.id)
            else store.moveOut(getApplication(), task.id)
            if (ok) onDone(nextPrivate) else onFail()
        }
    }

    /** Items flagged by older versions were never encrypted. */
    private fun encryptLegacyVaultItems() {
        viewModelScope.launch {
            archiveRepo.libraryTasks.first()
                .filter { it.isPrivateVault && !com.mediaarchiver.security.VaultStore.isEncrypted(it) }
                .forEach { com.mediaarchiver.security.VaultStore.moveIn(getApplication(), it.id) }
        }
    }

    fun renameTask(
        task: DownloadTaskEntity,
        newBaseName: String,
        onResult: (Result<com.mediaarchiver.domain.SingleRenameOutcome>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.renameTaskFile(task, newBaseName)
            result.onSuccess { outcome ->
                _lastRenameOutcome.value = outcome
            }
            onResult(result)
        }
    }

    fun undoLastRename(onResult: (Boolean) -> Unit = {}) {
        val last = _lastRenameOutcome.value ?: return
        _lastRenameOutcome.value = null
        viewModelScope.launch {
            val current = repository.getById(last.taskId)
            if (current == null) {
                onResult(false)
                return@launch
            }
            val result = repository.renameTaskFile(current, last.previousTitle)
            onResult(result.isSuccess)
        }
    }

    fun dismissRenameUndo() {
        _lastRenameOutcome.value = null
    }

    fun previewBulkRename(
        tasks: List<DownloadTaskEntity>,
        rule: com.mediaarchiver.domain.BulkRenameRule
    ): List<com.mediaarchiver.domain.RenamePreviewItem> =
        com.mediaarchiver.domain.SmartRenameEngine.previewBulkRename(tasks, rule)

    fun applyBulkRename(
        tasks: List<DownloadTaskEntity>,
        rule: com.mediaarchiver.domain.BulkRenameRule,
        onDone: (Int) -> Unit
    ) {
        viewModelScope.launch {
            val count = com.mediaarchiver.domain.SmartRenameEngine.applyBulkRename(
                context = getApplication(),
                taskDao = container.database.downloadTaskDao(),
                tasks = tasks,
                rule = rule
            )
            _selectedIds.value = emptySet()
            onDone(count)
        }
    }

    fun moveTaskToTrash(task: DownloadTaskEntity) {
        viewModelScope.launch {
            if (_detailTaskId.value == task.id) {
                _detailTaskId.value = null
            }
            if (task.isPrivateVault) {
                com.mediaarchiver.security.VaultStore.delete(getApplication(), task.id)
                return@launch
            }
            repository.moveToTrash(task.id)
        }
    }

    fun moveSelectedToTrash(): List<Long> {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return emptyList()
        _selectedIds.value = emptySet()
        viewModelScope.launch {
            repository.moveToTrashByIds(ids)
        }
        return ids
    }

    fun restoreFromTrash(taskId: Long) {
        viewModelScope.launch {
            repository.restoreFromTrash(taskId)
        }
    }

    fun restoreFromTrashByIds(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.restoreFromTrashByIds(ids)
        }
    }

    fun permanentlyDeleteTrashItem(task: DownloadTaskEntity, deleteMediaFile: Boolean = true) {
        viewModelScope.launch {
            repository.deleteHistoryItem(task, deleteMediaFile)
        }
    }

    fun emptyTrash(onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val removed = repository.emptyTrashPermanently(deleteMediaFiles = true)
            onDone(removed)
        }
    }

    fun deleteItem(task: DownloadTaskEntity, deleteMediaFile: Boolean) {
        viewModelScope.launch {
            if (_detailTaskId.value == task.id) {
                _detailTaskId.value = null
            }
            if (deleteMediaFile) {
                repository.deleteHistoryItem(task, deleteMediaFile = true)
            } else {
                repository.moveToTrash(task.id)
            }
        }
    }

    fun deleteSelected(deleteMediaFiles: Boolean) {
        val ids = _selectedIds.value
        val targets = filteredTasks.value.filter { it.id in ids }
        _selectedIds.value = emptySet()
        viewModelScope.launch {
            if (deleteMediaFiles) {
                targets.forEach { repository.deleteHistoryItem(it, true) }
            } else {
                repository.moveToTrashByIds(targets.map { it.id })
            }
        }
    }

    fun clearAllHistory() {
        _selectedIds.value = emptySet()
        _detailTaskId.value = null
        viewModelScope.launch {
            repository.clearAllHistory()
        }
    }
}
