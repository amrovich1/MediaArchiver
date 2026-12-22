package com.mediaarchiver.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediaarchiver.DownloadService
import com.mediaarchiver.R
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.SiteRuleEntity
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.DownloadPresetProfile
import com.mediaarchiver.data.prefs.FileTypeProfile
import com.mediaarchiver.data.prefs.GoogleDriveBackupSchedule
import com.mediaarchiver.data.prefs.GoogleDriveRestoreMode
import com.mediaarchiver.data.prefs.MotionLevel
import com.mediaarchiver.data.prefs.ThemeMode
import com.mediaarchiver.data.prefs.UserAgentPreset
import com.mediaarchiver.data.prefs.UserPreferences
import com.mediaarchiver.system.LauncherIconManager
import com.mediaarchiver.data.remote.DriveActionOutcome
import com.mediaarchiver.data.remote.DriveBackupMetadata
import com.mediaarchiver.data.remote.DriveErrorCode
import com.mediaarchiver.di.VeloAppContainer
import com.mediaarchiver.domain.BugReportExporter
import com.mediaarchiver.domain.DoctorReport
import com.mediaarchiver.domain.VaultHealthReport
import com.mediaarchiver.engine.Downloader
import com.mediaarchiver.engine.FlavorEngineProvider
import com.mediaarchiver.engine.UpdateCheckResult
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.monetization.CodeRedeemOutcome
import com.mediaarchiver.monetization.ProEntitlementState
import com.mediaarchiver.monetization.ProPlanId
import com.mediaarchiver.monetization.ProProductUi
import com.mediaarchiver.worker.GoogleDriveBackupWorker
import java.io.File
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

enum class PendingDriveOperation {
    NONE,
    UPLOAD,
    RESTORE,
    DELETE,
    FETCH_INFO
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
    val diagnosticMessage: String? = null,
    // Google Drive state
    val isDriveBusy: Boolean = false,
    val driveConfigured: Boolean = false,
    val drivePlayServicesOk: Boolean = true,
    val remoteBackupMeta: DriveBackupMetadata? = null,
    val pendingDriveConsent: PendingIntent? = null,
    val pendingDriveOp: PendingDriveOperation = PendingDriveOperation.NONE,
    val pendingDriveCookiePassphrase: String = "",
    val pendingDriveIncludeCookies: Boolean = false,
    val pendingDriveRestoreMode: GoogleDriveRestoreMode = GoogleDriveRestoreMode.MERGE,
    // Doctor state
    val isRunningDoctor: Boolean = false,
    val doctorReport: DoctorReport? = null,
    val diagnosticsReportText: String? = null
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val container = VeloAppContainer.from(application)
    private val settingsStore = container.settingsStore
    private val maintenanceUseCase = container.vaultMaintenanceUseCase
    private val backupRestoreUseCase = container.backupRestoreUseCase
    private val driveManager = container.googleDriveBackupManager
    private val doctorUseCase = container.downloadDoctorUseCase
    private val entitlementManager = container.entitlementManager
    private val orgDao = container.database.archiveOrganizationDao()

    val entitlementState: StateFlow<ProEntitlementState> = entitlementManager.entitlement
    val proProducts: StateFlow<List<ProProductUi>> = entitlementManager.products
    val supportsPlayBilling: Boolean
        get() = entitlementManager.supportsPlayStoreBilling

    private val _vaultHealth = MutableStateFlow(VaultHealthReport())
    val vaultHealth: StateFlow<VaultHealthReport> = _vaultHealth.asStateFlow()

    private val _requestedSection = MutableStateFlow<SettingsSection?>(null)
    val requestedSection: StateFlow<SettingsSection?> = _requestedSection.asStateFlow()

    val siteRules: StateFlow<List<SiteRuleEntity>> = orgDao.observeSiteRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preferences: StateFlow<UserPreferences> = settingsStore.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        settingsStore.getCachedOrDefault()
    )

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            hasCookies = Downloader.hasCookies(application),
            poToken = Downloader.getPoToken(application),
            visitorData = Downloader.getVisitorData(application),
            driveConfigured = driveManager.isConfigured(),
            drivePlayServicesOk = driveManager.isPlayServicesAvailable()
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

    fun toggleLightDarkInstant(currentlyDark: Boolean) {
        val next = if (currentlyDark) ThemeMode.LIGHT else ThemeMode.SOFT_DARK
        viewModelScope.launch { settingsStore.setThemeMode(next) }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setReduceMotion(enabled) }
    }

    fun setMotionLevel(level: MotionLevel) {
        viewModelScope.launch { settingsStore.setMotionLevel(level) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setHapticsEnabled(enabled) }
    }

    fun setLogoColorGold(useGold: Boolean) {
        val allowed = useGold && entitlementState.value.isProActive
        viewModelScope.launch {
            settingsStore.setLogoColorGold(allowed)
            LauncherIconManager.applyLauncherColor(getApplication(), allowed)
        }
    }

    fun setNotifyFinished(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setNotifyFinished(enabled) }
    }

    fun setNotifyFailed(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setNotifyFailed(enabled) }
    }

    fun setPerformanceMode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setPerformanceMode(enabled) }
    }

    fun setHideInRecents(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setHideInRecents(enabled) }
    }

    fun setPrivateVaultBiometricLock(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setPrivateVaultBiometricLock(enabled) }
    }

    fun setIncognitoModeDefault(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setIncognitoModeDefault(enabled) }
    }

    fun setTrashRetentionDays(days: Int) {
        viewModelScope.launch { settingsStore.setTrashRetentionDays(days) }
    }

    fun selectPresetProfile(profileId: String) {
        viewModelScope.launch { settingsStore.selectDownloadPresetProfile(profileId) }
    }

    fun updatePresetProfile(profile: DownloadPresetProfile) {
        viewModelScope.launch { settingsStore.updateDownloadPresetProfile(profile) }
    }

    fun upsertSiteRule(rule: SiteRuleEntity) {
        viewModelScope.launch(Dispatchers.IO) { orgDao.upsertSiteRule(rule) }
    }

    fun deleteSiteRule(hostPattern: String) {
        viewModelScope.launch(Dispatchers.IO) { orgDao.deleteSiteRule(hostPattern) }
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

    fun setMobileDataQuotaMb(quotaMb: Long) {
        viewModelScope.launch { settingsStore.setMobileDataQuotaMb(quotaMb) }
    }

    fun resetMobileDataUsage(doneMsg: String) {
        viewModelScope.launch {
            settingsStore.resetMobileDataUsage()
            _uiState.update { it.copy(diagnosticMessage = doneMsg) }
        }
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

    fun updateFileProfile(profile: FileTypeProfile) {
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

    fun setUserAgent(preset: UserAgentPreset, customUa: String) {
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
                    settingsStore.setHideInRecents(false)
                    settingsStore.setPrivateVaultBiometricLock(true)
                    settingsStore.setIncognitoModeDefault(false)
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

    // ---------- Google Sign-In & Drive AppData Backup ----------

    fun signInGoogle(activity: Activity) {
        if (_uiState.value.isDriveBusy) return
        _uiState.update { it.copy(isDriveBusy = true) }
        viewModelScope.launch {
            when (val res = driveManager.signInWithGoogle(activity)) {
                is DriveActionOutcome.Success -> {
                    GoogleDriveBackupWorker.syncScheduleFromPrefs(getApplication())
                    _uiState.update {
                        it.copy(
                            isDriveBusy = false,
                            diagnosticMessage = getApplication<Application>().getString(
                                R.string.drive_signed_in_toast,
                                res.data.email
                            )
                        )
                    }
                }
                is DriveActionOutcome.Error -> {
                    _uiState.update {
                        it.copy(isDriveBusy = false, diagnosticMessage = mapDriveError(res.code, res.detail))
                    }
                }
                is DriveActionOutcome.NeedsResolution -> {
                    _uiState.update { it.copy(isDriveBusy = false, pendingDriveConsent = res.pendingIntent) }
                }
            }
        }
    }

    fun signOutGoogle(activity: Activity) {
        if (_uiState.value.isDriveBusy) return
        _uiState.update { it.copy(isDriveBusy = true) }
        viewModelScope.launch {
            driveManager.signOut(activity)
            GoogleDriveBackupWorker.schedule(
                context = getApplication(),
                enabled = false,
                schedule = GoogleDriveBackupSchedule.DAILY,
                wifiOnly = true
            )
            _uiState.update {
                it.copy(
                    isDriveBusy = false,
                    remoteBackupMeta = null,
                    diagnosticMessage = getApplication<Application>().getString(R.string.drive_signed_out_toast)
                )
            }
        }
    }

    fun updateDriveConfig(
        autoEnabled: Boolean,
        schedule: GoogleDriveBackupSchedule,
        wifiOnly: Boolean,
        restoreMode: GoogleDriveRestoreMode,
        includeEncryptedCookies: Boolean
    ) {
        viewModelScope.launch {
            settingsStore.setDriveBackupConfig(
                autoEnabled = autoEnabled,
                schedule = schedule,
                wifiOnly = wifiOnly,
                restoreMode = restoreMode,
                includeEncryptedCookies = includeEncryptedCookies
            )
            GoogleDriveBackupWorker.syncScheduleFromPrefs(getApplication())
        }
    }

    fun startDriveOperation(
        activity: Activity,
        op: PendingDriveOperation,
        includeCookies: Boolean = false,
        cookiePassphrase: String = "",
        restoreMode: GoogleDriveRestoreMode = preferences.value.driveRestoreMode
    ) {
        if (_uiState.value.isDriveBusy) return
        if (op == PendingDriveOperation.UPLOAD && includeCookies && cookiePassphrase.length < 4) {
            _uiState.update {
                it.copy(diagnosticMessage = getApplication<Application>().getString(R.string.drive_passphrase_short))
            }
            return
        }
        _uiState.update {
            it.copy(
                isDriveBusy = true,
                pendingDriveOp = op,
                pendingDriveIncludeCookies = includeCookies,
                pendingDriveCookiePassphrase = cookiePassphrase,
                pendingDriveRestoreMode = restoreMode
            )
        }
        viewModelScope.launch {
            when (val authRes = driveManager.authorizeDriveScope(activity)) {
                is DriveActionOutcome.Success -> executeAuthorizedDriveOp(authRes.data)
                is DriveActionOutcome.NeedsResolution -> {
                    _uiState.update { it.copy(pendingDriveConsent = authRes.pendingIntent) }
                }
                is DriveActionOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            isDriveBusy = false,
                            pendingDriveOp = PendingDriveOperation.NONE,
                            diagnosticMessage = mapDriveError(authRes.code, authRes.detail)
                        )
                    }
                }
            }
        }
    }

    fun onDriveConsentResult(activity: Activity, ok: Boolean, data: Intent?) {
        _uiState.update { it.copy(pendingDriveConsent = null) }
        if (!ok) {
            _uiState.update {
                it.copy(
                    isDriveBusy = false,
                    pendingDriveOp = PendingDriveOperation.NONE,
                    diagnosticMessage = getApplication<Application>().getString(R.string.drive_err_cancelled)
                )
            }
            return
        }
        val token = driveManager.extractTokenFromConsentResult(activity, data)
        if (token.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    isDriveBusy = false,
                    pendingDriveOp = PendingDriveOperation.NONE,
                    diagnosticMessage = getApplication<Application>().getString(R.string.drive_err_auth)
                )
            }
            return
        }
        viewModelScope.launch { executeAuthorizedDriveOp(token) }
    }

    fun consumePendingConsentIntent() {
        _uiState.update { it.copy(pendingDriveConsent = null) }
    }

    private suspend fun executeAuthorizedDriveOp(accessToken: String) {
        val state = _uiState.value
        val op = state.pendingDriveOp
        val ctx = getApplication<Application>()
        when (op) {
            PendingDriveOperation.UPLOAD -> {
                when (val res = driveManager.uploadBackupNow(
                    accessToken = accessToken,
                    includeCookies = state.pendingDriveIncludeCookies,
                    cookiePassphrase = state.pendingDriveCookiePassphrase
                )) {
                    is DriveActionOutcome.Success -> _uiState.update {
                        it.copy(
                            isDriveBusy = false,
                            pendingDriveOp = PendingDriveOperation.NONE,
                            remoteBackupMeta = res.data,
                            diagnosticMessage = ctx.getString(R.string.drive_upload_success, formatBytes(res.data.sizeBytes))
                        )
                    }
                    is DriveActionOutcome.Error -> _uiState.update {
                        it.copy(
                            isDriveBusy = false,
                            pendingDriveOp = PendingDriveOperation.NONE,
                            diagnosticMessage = mapDriveError(res.code, res.detail)
                        )
                    }
                    is DriveActionOutcome.NeedsResolution -> _uiState.update {
                        it.copy(isDriveBusy = false, pendingDriveOp = PendingDriveOperation.NONE)
                    }
                }
            }
            PendingDriveOperation.RESTORE -> {
                when (val res = driveManager.restoreBackupFromDrive(
                    accessToken = accessToken,
                    mode = state.pendingDriveRestoreMode,
                    cookiePassphrase = state.pendingDriveCookiePassphrase
                )) {
                    is DriveActionOutcome.Success -> {
                        val out = res.data
                        _uiState.update {
                            it.copy(
                                isDriveBusy = false,
                                pendingDriveOp = PendingDriveOperation.NONE,
                                diagnosticMessage = ctx.getString(
                                    R.string.drive_restore_success,
                                    out.tasksCount,
                                    out.collectionsCount,
                                    out.cookiesRestored
                                )
                            )
                        }
                    }
                    is DriveActionOutcome.Error -> _uiState.update {
                        it.copy(
                            isDriveBusy = false,
                            pendingDriveOp = PendingDriveOperation.NONE,
                            diagnosticMessage = mapDriveError(res.code, res.detail)
                        )
                    }
                    is DriveActionOutcome.NeedsResolution -> _uiState.update {
                        it.copy(isDriveBusy = false, pendingDriveOp = PendingDriveOperation.NONE)
                    }
                }
            }
            PendingDriveOperation.DELETE -> {
                when (val res = driveManager.deleteBackupFromDrive(accessToken)) {
                    is DriveActionOutcome.Success -> _uiState.update {
                        it.copy(
                            isDriveBusy = false,
                            pendingDriveOp = PendingDriveOperation.NONE,
                            remoteBackupMeta = null,
                            diagnosticMessage = ctx.getString(R.string.drive_delete_success)
                        )
                    }
                    is DriveActionOutcome.Error -> _uiState.update {
                        it.copy(
                            isDriveBusy = false,
                            pendingDriveOp = PendingDriveOperation.NONE,
                            diagnosticMessage = mapDriveError(res.code, res.detail)
                        )
                    }
                    is DriveActionOutcome.NeedsResolution -> _uiState.update {
                        it.copy(isDriveBusy = false, pendingDriveOp = PendingDriveOperation.NONE)
                    }
                }
            }
            PendingDriveOperation.FETCH_INFO -> {
                when (val res = driveManager.fetchRemoteBackupInfo(accessToken)) {
                    is DriveActionOutcome.Success -> _uiState.update {
                        it.copy(
                            isDriveBusy = false,
                            pendingDriveOp = PendingDriveOperation.NONE,
                            remoteBackupMeta = res.data
                        )
                    }
                    is DriveActionOutcome.Error -> _uiState.update {
                        it.copy(isDriveBusy = false, pendingDriveOp = PendingDriveOperation.NONE)
                    }
                    is DriveActionOutcome.NeedsResolution -> _uiState.update {
                        it.copy(isDriveBusy = false, pendingDriveOp = PendingDriveOperation.NONE)
                    }
                }
            }
            PendingDriveOperation.NONE -> {
                _uiState.update { it.copy(isDriveBusy = false) }
            }
        }
    }

    private fun mapDriveError(code: DriveErrorCode, detail: String): String {
        val ctx = getApplication<Application>()
        return when (code) {
            DriveErrorCode.GMS_UNAVAILABLE -> ctx.getString(R.string.drive_err_gms)
            DriveErrorCode.CLIENT_ID_MISSING -> ctx.getString(R.string.drive_err_client_id)
            DriveErrorCode.CANCELLED -> ctx.getString(R.string.drive_err_cancelled)
            DriveErrorCode.NO_CREDENTIAL -> ctx.getString(R.string.drive_err_no_cred)
            DriveErrorCode.NOT_SIGNED_IN -> ctx.getString(R.string.drive_err_not_signed_in)
            DriveErrorCode.NO_BACKUP_FOUND -> ctx.getString(R.string.drive_err_no_backup)
            DriveErrorCode.AUTH_REQUIRED -> ctx.getString(R.string.drive_err_auth)
            DriveErrorCode.NETWORK_OR_API -> ctx.getString(R.string.drive_err_network, detail.take(90))
        }
    }

    // ---------- Download Doctor & Diagnostics ----------

    fun runDownloadDoctor() {
        if (_uiState.value.isRunningDoctor) return
        _uiState.update { it.copy(isRunningDoctor = true) }
        viewModelScope.launch {
            val isAr = preferences.value.language == AppLanguage.ARABIC
            val report = doctorUseCase.runDiagnosis(isAr)
            _uiState.update { it.copy(isRunningDoctor = false, doctorReport = report) }
        }
    }

    fun generateDiagnosticsReport() {
        viewModelScope.launch {
            val text = doctorUseCase.buildZeroSecretDiagnosticsReport()
            _uiState.update { it.copy(diagnosticsReportText = text) }
        }
    }

    fun consumeDiagnosticsReport() {
        _uiState.update { it.copy(diagnosticsReportText = null) }
    }

    fun wakeStuckQueue(toastMsg: String) {
        DownloadService.wakeQueue(getApplication())
        _uiState.update { it.copy(diagnosticMessage = toastMsg) }
    }

    // ---------- Engine / Vault / Backup ----------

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
            val res = withContext(Dispatchers.IO) { FlavorEngineProvider.backend.checkForAppUpdate() }
            _uiState.update {
                it.copy(
                    isCheckingAppUpdate = false,
                    appUpdateResult = if (res == null || (silent && res is UpdateCheckResult.Error)) it.appUpdateResult else res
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

    fun purchaseProPlan(activity: Activity, plan: ProPlanId) {
        entitlementManager.launchPurchase(activity, plan)
    }

    fun restoreProPurchases() {
        entitlementManager.restorePurchases()
    }

    fun openPlayPromoRedemption(activity: Activity) {
        entitlementManager.openPlayPromoRedemption(activity)
    }

    fun redeemEntitlementCode(rawCode: String, plan: com.mediaarchiver.monetization.ProPlanId): CodeRedeemOutcome {
        return entitlementManager.redeemSignedCode(rawCode, plan)
    }

    fun clearProEntitlement() {
        entitlementManager.clearEntitlement()
    }

    fun exportSanitizedBugReportZip(onReady: (File) -> Unit) {
        viewModelScope.launch {
            val zipFile = withContext(Dispatchers.IO) {
                val recentTasks = container.database.downloadTaskDao().getAllTasks().takeLast(25)
                BugReportExporter.exportSanitizedZip(
                    ctx = getApplication(),
                    prefs = preferences.value,
                    recentTasks = recentTasks
                )
            }
            onReady(zipFile)
        }
    }

    fun clearDiagnosticMessage() {
        _uiState.update { it.copy(diagnosticMessage = null) }
    }
}
