package com.mediaarchiver.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.data.prefs.ThemeMode
import com.mediaarchiver.data.prefs.UserPreferences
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

data class SettingsUiState(
    val hasCookies: Boolean = false,
    val poToken: String = "",
    val visitorData: String = "",
    val isUpdatingEngine: Boolean = false,
    val engineVersionText: String = "",
    val isCheckingAppUpdate: Boolean = false,
    val appUpdateResult: UpdateCheckResult? = null,
    val diagnosticMessage: String? = null
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = SettingsDataStore(application)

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

    fun setMaxConcurrent(count: Int) {
        viewModelScope.launch { settingsStore.setMaxConcurrentDownloads(count) }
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

    fun clearTempCache(clearedTemplate: (String) -> String) {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = Downloader.clearTempCache(getApplication())
            _uiState.update {
                it.copy(diagnosticMessage = clearedTemplate(formatBytes(freed)))
            }
        }
    }

    fun clearDiagnosticMessage() {
        _uiState.update { it.copy(diagnosticMessage = null) }
    }
}
