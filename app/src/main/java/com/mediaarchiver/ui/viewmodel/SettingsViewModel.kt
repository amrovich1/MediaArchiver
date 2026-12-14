package com.mediaarchiver.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.data.prefs.ThemeMode
import com.mediaarchiver.data.prefs.UserPreferences
import com.mediaarchiver.di.VeloAppContainer
import com.mediaarchiver.domain.VaultHealthReport
import com.mediaarchiver.engine.AppUpdater
import com.mediaarchiver.engine.Downloader
import com.mediaarchiver.engine.UpdateCheckResult
import com.mediaarchiver.engine.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SettingsSection {
    APPEARANCE,
    DOWNLOADS,
    PROFILES,
    ACCOUNTS,
    NETWORK,
    STORAGE,
    ENGINE,
    PRIVACY,
    ABOUT
}

data class SettingsUiState(
    val searchQuery: String = "",
    val hasCookies: Boolean = false,
    val poToken: String = "",
    val visitorData: String = "",
    val isUpdatingEngine: Boolean = false,
    val engineVersionText: String = "",
    val isCheckingAppUpdate: Boolean = false,
    val appUpdateResult: UpdateCheckResult? = null,
    val isScanningHealth: Boolean = false,
    val isBackingUp: Boolean = false,
    val diagnosticMessage: String? = null
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val container = VeloAppContainer.from(application)
    private val settingsStore = container.settingsStore
    private val maintenanceUseCase = container.vaultMaintenanceUseCase
    private val backupRestoreUseCase = container.backupRestoreUseCase

    private val _vaultHealth = MutableStateFlow(VaultHealthReport())
    val vaultHealth: StateFlow<VaultHealthReport> = _vaultHealth.asStateFlow()

    private val _requestedSection = MutableStateFlow<SettingsSection?>(null)
    val requestedSection: StateFlow<SettingsSection?> = _requestedSection.asStateFlow()

    val preferences: StateFlow<UserPreferences> = settingsStore.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserPreferences()
    )

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            hasCookies = Downloader.hasCookies(application),
            poToken = Downloader.getPoToken(application),
            visitorData = Downloader.getVisitorData(application)
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val ver = Downloader.getEngineVersion(application)
            if (!ver.isNullOrBlank()) {
                settingsStore.setEngineVersion(ver)
                _uiState.update { it.copy(engineVersionText = ver) }
            }
        }
        checkForAppUpdate(silent = true)
    }

    fun openSection(section: SettingsSection) {
        _requestedSection.value = section
    }

    fun consumeRequestedSection() {
        _requestedSection.value = null
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setOnboardingCompleted(completed: Boolean = true) {
        viewModelScope.launch { settingsStore.setOnboardingCompleted(completed) }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch { settingsStore.setLanguage(lang) }
    }

    fun toggleLanguageQuick() {
        val current = preferences.value.language
        val next = if (current == AppLanguage.ENGLISH) AppLanguage.ARABIC else AppLanguage.ENGLISH
        setLanguage(next)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setReduceMotion(enabled) }
    }

    fun setMaxConcurrent(count: Int) {
        viewModelScope.launch { settingsStore.setMaxConcurrentDownloads(count) }
    }

    fun setConcurrentFragments(count: Int) {
        viewModelScope.launch { settingsStore.setConcurrentFragments(count) }
    }

    fun setDirectSegments(count: Int) {
        viewModelScope.launch { settingsStore.setDirectSegments(count) }
    }

    fun setDefaultMediaType(type: MediaType) {
        viewModelScope.launch { settingsStore.setDefaultMediaType(type) }
    }

    fun setDefaultQuality(height: Int) {
        viewModelScope.launch { settingsStore.setDefaultMaxHeight(height) }
    }

    fun setDefaultAudioFormat(format: AudioFormat) {
        viewModelScope.launch { settingsStore.setDefaultAudioFormat(format) }
    }

    fun setRememberCaptureChoices(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setRememberCaptureChoices(enabled) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setWifiOnly(enabled) }
    }

    fun setConfirmBeforeDownload(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setConfirmBeforeDownload(enabled) }
    }

    fun setDefaultVideoContainer(container: VideoContainer) {
        viewModelScope.launch { settingsStore.setDefaultVideoContainer(container) }
    }

    fun setDefaultAudioBitrateKbps(kbps: Int) {
        viewModelScope.launch { settingsStore.setDefaultAudioBitrateKbps(kbps) }
    }

    fun setEmbedArtwork(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setEmbedArtwork(enabled) }
    }

    fun setFilenameTemplate(template: String) {
        viewModelScope.launch { settingsStore.setFilenameTemplate(template) }
    }

    fun setAutoSubfolderByPlatform(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoSubfolderByPlatform(enabled) }
    }

    fun setGlobalSpeedLimitKbps(kbps: Int) {
        viewModelScope.launch { settingsStore.setGlobalSpeedLimitKbps(kbps) }
    }

    fun setScheduleChargingOnly(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setScheduleChargingOnly(enabled) }
    }

    fun setSmartQualityEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setSmartQualityEnabled(enabled) }
    }

    fun updateFileProfile(profile: com.mediaarchiver.data.prefs.FileTypeProfile) {
        viewModelScope.launch { settingsStore.setFileProfile(profile) }
    }

    fun updateNetworkTuning(
        maxConnectionsPerHost: Int,
        connectTimeoutSec: Int,
        readTimeoutSec: Int,
        maxRetries: Int,
        maxRedirects: Int
    ) {
        viewModelScope.launch {
            settingsStore.setNetworkTuning(
                maxConnectionsPerHost = maxConnectionsPerHost,
                connectTimeoutSec = connectTimeoutSec,
                readTimeoutSec = readTimeoutSec,
                maxRetries = maxRetries,
                maxRedirects = maxRedirects
            )
        }
    }

    fun setUserAgent(preset: com.mediaarchiver.data.prefs.UserAgentPreset, customUa: String) {
        viewModelScope.launch { settingsStore.setUserAgent(preset, customUa) }
    }

    fun setTorrentSettings(wifiOnly: Boolean, maxActive: Int, seedAfterFinish: Boolean) {
        viewModelScope.launch { settingsStore.setTorrentSettings(wifiOnly, maxActive, seedAfterFinish) }
    }

    fun onPoTokenChange(value: String) {
        _uiState.update { it.copy(poToken = value) }
    }

    fun onVisitorDataChange(value: String) {
        _uiState.update { it.copy(visitorData = value) }
    }

    fun saveAdvancedTokens(savedMessage: String) {
        val state = _uiState.value
        Downloader.setPoToken(getApplication(), state.poToken)
        Downloader.setVisitorData(getApplication(), state.visitorData)
        _uiState.update { it.copy(diagnosticMessage = savedMessage) }
    }

    fun importCookies(uri: Uri, okMessage: String, failMessage: String) {
        val ok = Downloader.importCookies(getApplication(), uri)
        _uiState.update {
            it.copy(
                hasCookies = Downloader.hasCookies(getApplication()),
                diagnosticMessage = if (ok) okMessage else failMessage
            )
        }
    }

    fun deleteCookies(deletedMessage: String) {
        Downloader.clearCookies(getApplication())
        _uiState.update {
            it.copy(hasCookies = false, diagnosticMessage = deletedMessage)
        }
    }

    fun resetSection(section: SettingsSection, doneMessage: String) {
        viewModelScope.launch {
            when (section) {
                SettingsSection.APPEARANCE -> settingsStore.resetAppearanceDefaults()
                SettingsSection.DOWNLOADS,
                SettingsSection.PROFILES -> settingsStore.resetDownloadDefaults()
                SettingsSection.NETWORK -> settingsStore.resetNetworkDefaults()
                SettingsSection.PRIVACY -> {
                    Downloader.clearCookies(getApplication())
                    Downloader.setPoToken(getApplication(), "")
                    Downloader.setVisitorData(getApplication(), "")
                    _uiState.update {
                        it.copy(hasCookies = false, poToken = "", visitorData = "")
                    }
                }
                SettingsSection.ENGINE -> {
                    settingsStore.setConcurrentFragments(4)
                    settingsStore.setDirectSegments(8)
                    settingsStore.setMaxConcurrentDownloads(3)
                }
                SettingsSection.ACCOUNTS,
                SettingsSection.STORAGE,
                SettingsSection.ABOUT -> Unit
            }
            _uiState.update { it.copy(diagnosticMessage = doneMessage) }
        }
    }

    fun updateEngine() {
        if (_uiState.value.isUpdatingEngine) return
        _uiState.update { it.copy(isUpdatingEngine = true, diagnosticMessage = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val summary = Downloader.updateEngine(getApplication())
                    val ver = Downloader.getEngineVersion(getApplication()).orEmpty()
                    if (ver.isNotBlank()) settingsStore.setEngineVersion(ver)
                    summary to ver
                } catch (e: Exception) {
                    val reason = (e.message ?: "Update failed")
                        .lines()
                        .lastOrNull { it.isNotBlank() }
                        ?.take(200) ?: "Update failed"
                    reason to _uiState.value.engineVersionText
                }
            }
            _uiState.update {
                it.copy(
                    isUpdatingEngine = false,
                    diagnosticMessage = result.first,
                    engineVersionText = result.second
                )
            }
        }
    }

    fun checkForAppUpdate(silent: Boolean = false) {
        if (_uiState.value.isCheckingAppUpdate) return
        _uiState.update { it.copy(isCheckingAppUpdate = true) }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { AppUpdater.checkForUpdate() }
            _uiState.update {
                it.copy(
                    isCheckingAppUpdate = false,
                    appUpdateResult = if (silent && res is UpdateCheckResult.Error) it.appUpdateResult else res
                )
            }
        }
    }

    fun refreshVaultHealth() {
        if (_uiState.value.isScanningHealth) return
        _uiState.update { it.copy(isScanningHealth = true) }
        viewModelScope.launch {
            _vaultHealth.value = maintenanceUseCase.scanVaultHealth()
            _uiState.update { it.copy(isScanningHealth = false) }
        }
    }

    fun cleanMissingFiles(cleanedFormatter: (Int) -> String) {
        val ids = _vaultHealth.value.missingFileItems.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            maintenanceUseCase.removeRecordsByIds(ids)
            _vaultHealth.value = maintenanceUseCase.scanVaultHealth()
            _uiState.update { it.copy(diagnosticMessage = cleanedFormatter(ids.size)) }
        }
    }

    fun cleanDuplicateRecords(cleanedFormatter: (Int) -> String) {
        val ids = _vaultHealth.value.duplicateItems.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            maintenanceUseCase.removeRecordsByIds(ids)
            _vaultHealth.value = maintenanceUseCase.scanVaultHealth()
            _uiState.update { it.copy(diagnosticMessage = cleanedFormatter(ids.size)) }
        }
    }

    fun exportBackup(
        uri: Uri,
        okFormatter: (Int, Int, Int) -> String,
        failMessage: String
    ) {
        if (_uiState.value.isBackingUp) return
        _uiState.update { it.copy(isBackingUp = true) }
        viewModelScope.launch {
            val res = backupRestoreUseCase.exportToUri(uri)
            _uiState.update { state ->
                val msg = res.fold(
                    onSuccess = { out -> okFormatter(out.tasksCount, out.collectionsCount, out.tagsCount) },
                    onFailure = { failMessage }
                )
                state.copy(isBackingUp = false, diagnosticMessage = msg)
            }
        }
    }

    fun importBackup(
        uri: Uri,
        okFormatter: (Int, Int, Int) -> String,
        failMessage: String
    ) {
        if (_uiState.value.isBackingUp) return
        _uiState.update { it.copy(isBackingUp = true) }
        viewModelScope.launch {
            val res = backupRestoreUseCase.importFromUri(uri)
            _vaultHealth.value = maintenanceUseCase.scanVaultHealth()
            _uiState.update { state ->
                val msg = res.fold(
                    onSuccess = { out -> okFormatter(out.tasksCount, out.collectionsCount, out.tagsCount) },
                    onFailure = { failMessage }
                )
                state.copy(isBackingUp = false, diagnosticMessage = msg)
            }
        }
    }

    fun clearTempCache(clearedTemplate: (String) -> String) {
        viewModelScope.launch(Dispatchers.IO) {
            val keepIds = container.database.downloadTaskDao().getResumableTaskIds().toSet()
            val freed = Downloader.clearTempCache(getApplication(), keepIds)
            _vaultHealth.value = maintenanceUseCase.scanVaultHealth()
            _uiState.update {
                it.copy(diagnosticMessage = clearedTemplate(formatBytes(freed)))
            }
        }
    }

    fun clearDiagnosticMessage() {
        _uiState.update { it.copy(diagnosticMessage = null) }
    }
}
