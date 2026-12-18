package com.mediaarchiver.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.VideoContainer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import java.util.Locale

private val Context.veloDataStore: DataStore<Preferences> by preferencesDataStore(name = "velo_settings")

enum class AppLanguage {
    ARABIC,
    ENGLISH,
    SYSTEM
}

enum class ThemeMode {
    SOFT_DARK,
    AMOLED,
    LIGHT,
    AUTO_TIME,
    SYSTEM;

    companion object {
        fun fromStored(raw: String?): ThemeMode {
            if (raw.isNullOrBlank()) return SYSTEM
            if (raw == "CALM_DARK") return SOFT_DARK
            return runCatching { valueOf(raw) }.getOrDefault(SYSTEM)
        }
    }
}

enum class MotionLevel(val raw: String) {
    FULL("full"),
    REDUCED("reduced"),
    OFF("off");

    companion object {
        fun fromStored(raw: String?, legacyReduceMotion: Boolean = false): MotionLevel {
            if (raw.isNullOrBlank()) {
                return if (legacyReduceMotion) REDUCED else FULL
            }
            return entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: FULL
        }
    }
}

@Serializable
data class RecentCaptureLink(
    val url: String,
    val title: String,
    val platform: String = "",
    val thumbnailUrl: String = "",
    val durationSec: Int = 0,
    val timestampMs: Long = System.currentTimeMillis()
)

@Serializable
data class PreferencesBackupSnapshot(
    val language: String = AppLanguage.SYSTEM.name,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val reduceMotion: Boolean = false,
    val maxConcurrentDownloads: Int = 3,
    val defaultMediaType: String = MediaType.VIDEO.name,
    val defaultMaxHeight: Int = 720,
    val defaultAudioFormat: String = AudioFormat.M4A.name,
    val preferredSubtitleLang: String? = null,
    val rememberCaptureChoices: Boolean = true,
    val wifiOnly: Boolean = false,
    val confirmBeforeDownload: Boolean = false,
    val defaultVideoContainer: String = VideoContainer.MP4.name,
    val defaultAudioBitrateKbps: Int = 192,
    val embedArtwork: Boolean = true,
    val filenameTemplate: String = "{title}",
    val autoSubfolderByPlatform: Boolean = false,
    val globalSpeedLimitKbps: Int = 0,
    val scheduleChargingOnly: Boolean = false,
    val smartQualityEnabled: Boolean = true,
    val hideInRecents: Boolean = false,
    val concurrentFragments: Int = 4,
    val directSegments: Int = 8,
    val fileTypeProfilesJson: String = "",
    val maxConnectionsPerHost: Int = 8,
    val connectTimeoutSec: Int = 20,
    val readTimeoutSec: Int = 35,
    val maxRetries: Int = 10,
    val maxRedirects: Int = 10,
    val userAgentPreset: String = UserAgentPreset.DESKTOP.name,
    val customUserAgent: String = "",
    val torrentWifiOnly: Boolean = true,
    val torrentMaxActive: Int = 3,
    val torrentSeedAfterFinish: Boolean = false,
    val performanceMode: Boolean = false,
    val selectedProfileId: String = "fast",
    val downloadPresetProfilesJson: String = "",
    val mobileDataQuotaMb: Long = 0L,
    val trashRetentionDays: Int = 30,
    val privateVaultBiometricLock: Boolean = true,
    val incognitoModeDefault: Boolean = false
)

data class UserPreferences(
    val language: AppLanguage = defaultDeviceAppLanguage(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val reduceMotion: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val maxConcurrentDownloads: Int = 3,
    val defaultMediaType: MediaType = MediaType.VIDEO,
    val defaultMaxHeight: Int = 720,
    val defaultAudioFormat: AudioFormat = AudioFormat.M4A,
    val preferredSubtitleLang: String? = null,
    val rememberCaptureChoices: Boolean = true,
    val wifiOnly: Boolean = false,
    val confirmBeforeDownload: Boolean = false,
    val engineVersion: String = "",
    val recentLinks: List<RecentCaptureLink> = emptyList(),
    val defaultVideoContainer: VideoContainer = VideoContainer.MP4,
    val defaultAudioBitrateKbps: Int = 192,
    val embedArtwork: Boolean = true,
    val filenameTemplate: String = "{title}",
    val autoSubfolderByPlatform: Boolean = false,
    val globalSpeedLimitKbps: Int = 0,
    val scheduleChargingOnly: Boolean = false,
    val smartQualityEnabled: Boolean = true,
    val hideInRecents: Boolean = false,
    val concurrentFragments: Int = 4,
    val directSegments: Int = 8,
    val lastSuccessClient: String? = null,
    val lastSuccessClientCookies: Boolean = false,
    val fileTypeProfiles: Map<DownloadFileCategory, FileTypeProfile> = defaultFileTypeProfiles(),
    val maxConnectionsPerHost: Int = 8,
    val connectTimeoutSec: Int = 20,
    val readTimeoutSec: Int = 35,
    val maxRetries: Int = 10,
    val maxRedirects: Int = 10,
    val userAgentPreset: UserAgentPreset = UserAgentPreset.DESKTOP,
    val customUserAgent: String = "",
    val torrentWifiOnly: Boolean = true,
    val torrentMaxActive: Int = 3,
    val torrentSeedAfterFinish: Boolean = false,
    // New overhaul preferences
    val performanceMode: Boolean = false,
    val selectedProfileId: String = "fast",
    val downloadPresetProfiles: List<DownloadPresetProfile> = defaultDownloadPresetProfiles(),
    val mobileDataQuotaMb: Long = 0L,
    val mobileDataUsedBytes: Long = 0L,
    val mobileDataResetMonth: Int = 0,
    val trashRetentionDays: Int = 30,
    val privateVaultBiometricLock: Boolean = true,
    val incognitoModeDefault: Boolean = false,
    val driveAccountEmail: String = "",
    val driveAccountName: String = "",
    val driveAccountAvatarUrl: String = "",
    val driveAutoBackupEnabled: Boolean = true,
    val driveBackupSchedule: GoogleDriveBackupSchedule = GoogleDriveBackupSchedule.DAILY,
    val driveWifiOnly: Boolean = true,
    val driveRestoreMode: GoogleDriveRestoreMode = GoogleDriveRestoreMode.MERGE,
    val driveIncludeEncryptedCookies: Boolean = false,
    val driveLastBackupMs: Long = 0L,
    val driveLastBackupBytes: Long = 0L,
    // Velo Identity Pack v4 preferences
    val motionLevel: MotionLevel = MotionLevel.FULL,
    val hapticsEnabled: Boolean = true,
    val logoColorGold: Boolean = false,
    val notifyFinished: Boolean = true,
    val notifyFailed: Boolean = true
) {
    fun profileFor(category: DownloadFileCategory): FileTypeProfile =
        fileTypeProfiles[category] ?: FileTypeProfile(category = category)

    fun presetProfile(id: String = selectedProfileId): DownloadPresetProfile =
        downloadPresetProfiles.firstOrNull { it.id == id }
            ?: downloadPresetProfiles.first()

    fun effectiveUserAgent(): String = when (userAgentPreset) {
        UserAgentPreset.DESKTOP -> "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        UserAgentPreset.MOBILE -> "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        UserAgentPreset.CUSTOM -> customUserAgent.trim().ifBlank {
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        }
    }
}

fun defaultDeviceAppLanguage(): AppLanguage {
    return if (Locale.getDefault().language.equals("ar", ignoreCase = true)) {
        AppLanguage.ARABIC
    } else {
        AppLanguage.ENGLISH
    }
}

class SettingsDataStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedPreferences: UserPreferences? = null

    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent")
        val DEFAULT_MEDIA_TYPE = stringPreferencesKey("default_media_type")
        val DEFAULT_HEIGHT = intPreferencesKey("default_height")
        val DEFAULT_AUDIO = stringPreferencesKey("default_audio")
        val PREFERRED_SUBTITLE = stringPreferencesKey("preferred_subtitle")
        val REMEMBER_CAPTURE = booleanPreferencesKey("remember_capture_choices")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val CONFIRM_BEFORE_DOWNLOAD = booleanPreferencesKey("confirm_before_download")
        val ENGINE_VERSION = stringPreferencesKey("engine_version")
        val RECENT_LINKS = stringPreferencesKey("recent_capture_links")
        val DEFAULT_VIDEO_CONTAINER = stringPreferencesKey("default_video_container")
        val DEFAULT_AUDIO_BITRATE = intPreferencesKey("default_audio_bitrate")
        val EMBED_ARTWORK = booleanPreferencesKey("embed_artwork")
        val FILENAME_TEMPLATE = stringPreferencesKey("filename_template")
        val AUTO_SUBFOLDER_PLATFORM = booleanPreferencesKey("auto_subfolder_platform")
        val GLOBAL_SPEED_LIMIT_KBPS = intPreferencesKey("global_speed_limit_kbps")
        val SCHEDULE_CHARGING_ONLY = booleanPreferencesKey("schedule_charging_only")
        val SMART_QUALITY_ENABLED = booleanPreferencesKey("smart_quality_enabled")
        val HIDE_IN_RECENTS = booleanPreferencesKey("hide_in_recents")
        val CONCURRENT_FRAGMENTS = intPreferencesKey("concurrent_fragments")
        val DIRECT_SEGMENTS = intPreferencesKey("direct_segments")
        val LAST_SUCCESS_CLIENT = stringPreferencesKey("last_success_client")
        val LAST_SUCCESS_CLIENT_SET = booleanPreferencesKey("last_success_client_set")
        val LAST_SUCCESS_CLIENT_COOKIES = booleanPreferencesKey("last_success_client_cookies")
        val FILE_TYPE_PROFILES = stringPreferencesKey("file_type_profiles_json")
        val MAX_CONNECTIONS_PER_HOST = intPreferencesKey("max_connections_per_host")
        val CONNECT_TIMEOUT_SEC = intPreferencesKey("connect_timeout_sec")
        val READ_TIMEOUT_SEC = intPreferencesKey("read_timeout_sec")
        val MAX_RETRIES = intPreferencesKey("max_retries")
        val MAX_REDIRECTS = intPreferencesKey("max_redirects")
        val USER_AGENT_PRESET = stringPreferencesKey("user_agent_preset")
        val CUSTOM_USER_AGENT = stringPreferencesKey("custom_user_agent")
        val TORRENT_WIFI_ONLY = booleanPreferencesKey("torrent_wifi_only")
        val TORRENT_MAX_ACTIVE = intPreferencesKey("torrent_max_active")
        val TORRENT_SEED_AFTER_FINISH = booleanPreferencesKey("torrent_seed_after_finish")
        // Overhaul keys
        val PERFORMANCE_MODE = booleanPreferencesKey("performance_mode")
        val SELECTED_PROFILE_ID = stringPreferencesKey("selected_profile_id")
        val DOWNLOAD_PRESET_PROFILES = stringPreferencesKey("download_preset_profiles_json")
        val MOBILE_DATA_QUOTA_MB = longPreferencesKey("mobile_data_quota_mb")
        val MOBILE_DATA_USED_BYTES = longPreferencesKey("mobile_data_used_bytes")
        val MOBILE_DATA_RESET_MONTH = intPreferencesKey("mobile_data_reset_month")
        val TRASH_RETENTION_DAYS = intPreferencesKey("trash_retention_days")
        val PRIVATE_VAULT_BIOMETRIC = booleanPreferencesKey("private_vault_biometric_lock")
        val INCOGNITO_DEFAULT = booleanPreferencesKey("incognito_mode_default")
        val DRIVE_EMAIL = stringPreferencesKey("drive_account_email")
        val DRIVE_NAME = stringPreferencesKey("drive_account_name")
        val DRIVE_AVATAR = stringPreferencesKey("drive_account_avatar")
        val DRIVE_AUTO_BACKUP = booleanPreferencesKey("drive_auto_backup_enabled")
        val DRIVE_SCHEDULE = stringPreferencesKey("drive_backup_schedule")
        val DRIVE_WIFI_ONLY = booleanPreferencesKey("drive_wifi_only")
        val DRIVE_RESTORE_MODE = stringPreferencesKey("drive_restore_mode")
        val DRIVE_INCLUDE_COOKIES = booleanPreferencesKey("drive_include_encrypted_cookies")
        val DRIVE_LAST_BACKUP_MS = longPreferencesKey("drive_last_backup_ms")
        val DRIVE_LAST_BACKUP_BYTES = longPreferencesKey("drive_last_backup_bytes")
        // Identity Pack v4 keys
        val MOTION_LEVEL = stringPreferencesKey("motion_level")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val LOGO_COLOR_GOLD = booleanPreferencesKey("logo_color_gold")
        val NOTIFY_FINISHED = booleanPreferencesKey("notify_finished")
        val NOTIFY_FAILED = booleanPreferencesKey("notify_failed")
    }

    private fun decodeProfiles(raw: String?): Map<DownloadFileCategory, FileTypeProfile> {
        val defaults = defaultFileTypeProfiles().toMutableMap()
        if (raw.isNullOrBlank()) return defaults
        val stored = runCatching {
            json.decodeFromString<List<FileTypeProfile>>(raw)
        }.getOrNull() ?: return defaults
        stored.forEach { profile ->
            defaults[profile.category] = profile.copy(
                segments = profile.segments.coerceIn(1, 16),
                speedLimitKbps = profile.speedLimitKbps.coerceAtLeast(0),
                subfolder = profile.subfolder.trim().ifBlank { profile.category.defaultSubfolder },
                filenameTemplate = profile.filenameTemplate.trim().ifBlank { "{title}" }
            )
        }
        return defaults
    }

    private fun decodePresetProfiles(raw: String?): List<DownloadPresetProfile> {
        val defaults = defaultDownloadPresetProfiles()
        if (raw.isNullOrBlank()) return defaults
        val stored = runCatching {
            json.decodeFromString<List<DownloadPresetProfile>>(raw)
        }.getOrNull() ?: return defaults
        val byId = defaults.associateBy { it.id }.toMutableMap()
        stored.forEach { p ->
            byId[p.id] = p.copy(
                directSegments = p.directSegments.coerceIn(1, 16),
                concurrentFragments = p.concurrentFragments.coerceIn(1, 8),
                speedLimitKbps = p.speedLimitKbps.coerceAtLeast(0)
            )
        }
        return defaults.map { byId[it.id] ?: it }
    }

    private fun mapPreferences(prefs: Preferences): UserPreferences {
        val recents = runCatching {
            val raw = prefs[Keys.RECENT_LINKS].orEmpty()
            if (raw.isBlank()) emptyList()
            else json.decodeFromString<List<RecentCaptureLink>>(raw)
        }.getOrDefault(emptyList())

        val hasStoredClient = prefs[Keys.LAST_SUCCESS_CLIENT_SET] ?: false
        val storedClient = if (hasStoredClient) {
            prefs[Keys.LAST_SUCCESS_CLIENT]?.takeIf { it.isNotBlank() }
        } else null

        val deviceDefaultLang = defaultDeviceAppLanguage()
        val language = prefs[Keys.LANGUAGE]?.let { stored ->
            runCatching { AppLanguage.valueOf(stored) }.getOrNull()
        } ?: deviceDefaultLang

        return UserPreferences(
            language = language,
            themeMode = ThemeMode.fromStored(prefs[Keys.THEME_MODE]),
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
            hasCompletedOnboarding = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 3).coerceIn(1, 20),
            defaultMediaType = runCatching {
                MediaType.valueOf(prefs[Keys.DEFAULT_MEDIA_TYPE] ?: MediaType.VIDEO.name)
            }.getOrDefault(MediaType.VIDEO),
            defaultMaxHeight = prefs[Keys.DEFAULT_HEIGHT] ?: 720,
            defaultAudioFormat = runCatching {
                AudioFormat.valueOf(prefs[Keys.DEFAULT_AUDIO] ?: AudioFormat.M4A.name)
            }.getOrDefault(AudioFormat.M4A),
            preferredSubtitleLang = prefs[Keys.PREFERRED_SUBTITLE]?.takeIf { it.isNotBlank() },
            rememberCaptureChoices = prefs[Keys.REMEMBER_CAPTURE] ?: true,
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            confirmBeforeDownload = prefs[Keys.CONFIRM_BEFORE_DOWNLOAD] ?: false,
            engineVersion = prefs[Keys.ENGINE_VERSION] ?: "",
            recentLinks = recents,
            defaultVideoContainer = runCatching {
                VideoContainer.valueOf(prefs[Keys.DEFAULT_VIDEO_CONTAINER] ?: VideoContainer.MP4.name)
            }.getOrDefault(VideoContainer.MP4),
            defaultAudioBitrateKbps = (prefs[Keys.DEFAULT_AUDIO_BITRATE] ?: 192).let {
                if (it in listOf(128, 192, 320)) it else 192
            },
            embedArtwork = prefs[Keys.EMBED_ARTWORK] ?: true,
            filenameTemplate = prefs[Keys.FILENAME_TEMPLATE]?.takeIf { it.isNotBlank() } ?: "{title}",
            autoSubfolderByPlatform = prefs[Keys.AUTO_SUBFOLDER_PLATFORM] ?: false,
            globalSpeedLimitKbps = (prefs[Keys.GLOBAL_SPEED_LIMIT_KBPS] ?: 0).coerceAtLeast(0),
            scheduleChargingOnly = prefs[Keys.SCHEDULE_CHARGING_ONLY] ?: false,
            smartQualityEnabled = prefs[Keys.SMART_QUALITY_ENABLED] ?: true,
            hideInRecents = prefs[Keys.HIDE_IN_RECENTS] ?: false,
            concurrentFragments = (prefs[Keys.CONCURRENT_FRAGMENTS] ?: 4).coerceIn(1, 8),
            directSegments = (prefs[Keys.DIRECT_SEGMENTS] ?: 8).coerceIn(1, 16),
            lastSuccessClient = storedClient,
            lastSuccessClientCookies = prefs[Keys.LAST_SUCCESS_CLIENT_COOKIES] ?: false,
            fileTypeProfiles = decodeProfiles(prefs[Keys.FILE_TYPE_PROFILES]),
            maxConnectionsPerHost = (prefs[Keys.MAX_CONNECTIONS_PER_HOST] ?: 8).coerceIn(1, 16),
            connectTimeoutSec = (prefs[Keys.CONNECT_TIMEOUT_SEC] ?: 20).coerceIn(5, 120),
            readTimeoutSec = (prefs[Keys.READ_TIMEOUT_SEC] ?: 35).coerceIn(5, 180),
            maxRetries = (prefs[Keys.MAX_RETRIES] ?: 10).coerceIn(1, 30),
            maxRedirects = (prefs[Keys.MAX_REDIRECTS] ?: 10).coerceIn(1, 20),
            userAgentPreset = runCatching {
                UserAgentPreset.valueOf(prefs[Keys.USER_AGENT_PRESET] ?: UserAgentPreset.DESKTOP.name)
            }.getOrDefault(UserAgentPreset.DESKTOP),
            customUserAgent = prefs[Keys.CUSTOM_USER_AGENT].orEmpty(),
            torrentWifiOnly = prefs[Keys.TORRENT_WIFI_ONLY] ?: true,
            torrentMaxActive = (prefs[Keys.TORRENT_MAX_ACTIVE] ?: 3).coerceIn(1, 3),
            torrentSeedAfterFinish = prefs[Keys.TORRENT_SEED_AFTER_FINISH] ?: false,
            performanceMode = prefs[Keys.PERFORMANCE_MODE] ?: false,
            selectedProfileId = prefs[Keys.SELECTED_PROFILE_ID]?.ifBlank { "fast" } ?: "fast",
            downloadPresetProfiles = decodePresetProfiles(prefs[Keys.DOWNLOAD_PRESET_PROFILES]),
            mobileDataQuotaMb = (prefs[Keys.MOBILE_DATA_QUOTA_MB] ?: 0L).coerceAtLeast(0L),
            mobileDataUsedBytes = (prefs[Keys.MOBILE_DATA_USED_BYTES] ?: 0L).coerceAtLeast(0L),
            mobileDataResetMonth = prefs[Keys.MOBILE_DATA_RESET_MONTH] ?: 0,
            trashRetentionDays = (prefs[Keys.TRASH_RETENTION_DAYS] ?: 30).coerceIn(1, 90),
            privateVaultBiometricLock = prefs[Keys.PRIVATE_VAULT_BIOMETRIC] ?: true,
            incognitoModeDefault = prefs[Keys.INCOGNITO_DEFAULT] ?: false,
            driveAccountEmail = prefs[Keys.DRIVE_EMAIL].orEmpty(),
            driveAccountName = prefs[Keys.DRIVE_NAME].orEmpty(),
            driveAccountAvatarUrl = prefs[Keys.DRIVE_AVATAR].orEmpty(),
            driveAutoBackupEnabled = prefs[Keys.DRIVE_AUTO_BACKUP] ?: true,
            driveBackupSchedule = runCatching {
                GoogleDriveBackupSchedule.valueOf(prefs[Keys.DRIVE_SCHEDULE] ?: GoogleDriveBackupSchedule.DAILY.name)
            }.getOrDefault(GoogleDriveBackupSchedule.DAILY),
            driveWifiOnly = prefs[Keys.DRIVE_WIFI_ONLY] ?: true,
            driveRestoreMode = runCatching {
                GoogleDriveRestoreMode.valueOf(prefs[Keys.DRIVE_RESTORE_MODE] ?: GoogleDriveRestoreMode.MERGE.name)
            }.getOrDefault(GoogleDriveRestoreMode.MERGE),
            driveIncludeEncryptedCookies = prefs[Keys.DRIVE_INCLUDE_COOKIES] ?: false,
            driveLastBackupMs = prefs[Keys.DRIVE_LAST_BACKUP_MS] ?: 0L,
            driveLastBackupBytes = prefs[Keys.DRIVE_LAST_BACKUP_BYTES] ?: 0L,
            motionLevel = MotionLevel.fromStored(
                raw = prefs[Keys.MOTION_LEVEL],
                legacyReduceMotion = prefs[Keys.REDUCE_MOTION] ?: false
            ),
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            logoColorGold = prefs[Keys.LOGO_COLOR_GOLD] ?: false,
            notifyFinished = prefs[Keys.NOTIFY_FINISHED] ?: true,
            notifyFailed = prefs[Keys.NOTIFY_FAILED] ?: true
        )
    }

    val preferences: Flow<UserPreferences> = context.veloDataStore.data
        .map { prefs -> mapPreferences(prefs) }
        .onEach { cachedPreferences = it }

    fun getCachedOrDefault(): UserPreferences = cachedPreferences ?: UserPreferences()

    fun isPreloaded(): Boolean = cachedPreferences != null

    suspend fun preload(): UserPreferences {
        cachedPreferences?.let { return it }
        return preferences.first().also { cachedPreferences = it }
    }

    fun preloadBlocking(timeoutMs: Long = 350L): UserPreferences {
        cachedPreferences?.let { return it }
        return runCatching {
            runBlocking {
                withTimeoutOrNull(timeoutMs) { preferences.first() }
            }
        }.getOrNull() ?: UserPreferences()
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.veloDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.veloDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.veloDataStore.edit {
            it[Keys.REDUCE_MOTION] = enabled
            it[Keys.MOTION_LEVEL] = if (enabled) MotionLevel.REDUCED.raw else MotionLevel.FULL.raw
        }
    }

    suspend fun setMotionLevel(level: MotionLevel) {
        context.veloDataStore.edit {
            it[Keys.MOTION_LEVEL] = level.raw
            it[Keys.REDUCE_MOTION] = level != MotionLevel.FULL
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setLogoColorGold(useGold: Boolean) {
        context.veloDataStore.edit { it[Keys.LOGO_COLOR_GOLD] = useGold }
    }

    suspend fun setNotifyFinished(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.NOTIFY_FINISHED] = enabled }
    }

    suspend fun setNotifyFailed(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.NOTIFY_FAILED] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.veloDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setMaxConcurrentDownloads(count: Int) {
        context.veloDataStore.edit { it[Keys.MAX_CONCURRENT] = count.coerceIn(1, 20) }
    }

    suspend fun setDefaultMediaType(type: MediaType) {
        context.veloDataStore.edit { it[Keys.DEFAULT_MEDIA_TYPE] = type.name }
    }

    suspend fun setDefaultMaxHeight(height: Int) {
        context.veloDataStore.edit { it[Keys.DEFAULT_HEIGHT] = height }
    }

    suspend fun setDefaultAudioFormat(format: AudioFormat) {
        context.veloDataStore.edit { it[Keys.DEFAULT_AUDIO] = format.name }
    }

    suspend fun setPreferredSubtitleLang(lang: String?) {
        context.veloDataStore.edit { it[Keys.PREFERRED_SUBTITLE] = lang.orEmpty() }
    }

    suspend fun setRememberCaptureChoices(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.REMEMBER_CAPTURE] = enabled }
    }

    suspend fun setWifiOnly(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun setConfirmBeforeDownload(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.CONFIRM_BEFORE_DOWNLOAD] = enabled }
    }

    suspend fun setEngineVersion(version: String) {
        context.veloDataStore.edit { it[Keys.ENGINE_VERSION] = version }
    }

    suspend fun setDefaultVideoContainer(container: VideoContainer) {
        context.veloDataStore.edit { it[Keys.DEFAULT_VIDEO_CONTAINER] = container.name }
    }

    suspend fun setDefaultAudioBitrateKbps(kbps: Int) {
        context.veloDataStore.edit { it[Keys.DEFAULT_AUDIO_BITRATE] = kbps.coerceIn(64, 320) }
    }

    suspend fun setEmbedArtwork(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.EMBED_ARTWORK] = enabled }
    }

    suspend fun setFilenameTemplate(template: String) {
        val clean = template.trim().ifBlank { "{title}" }
        context.veloDataStore.edit { it[Keys.FILENAME_TEMPLATE] = clean }
    }

    suspend fun setAutoSubfolderByPlatform(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.AUTO_SUBFOLDER_PLATFORM] = enabled }
    }

    suspend fun setGlobalSpeedLimitKbps(kbps: Int) {
        context.veloDataStore.edit { it[Keys.GLOBAL_SPEED_LIMIT_KBPS] = kbps.coerceAtLeast(0) }
    }

    suspend fun setScheduleChargingOnly(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.SCHEDULE_CHARGING_ONLY] = enabled }
    }

    suspend fun setSmartQualityEnabled(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.SMART_QUALITY_ENABLED] = enabled }
    }

    suspend fun setHideInRecents(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.HIDE_IN_RECENTS] = enabled }
    }

    suspend fun setConcurrentFragments(count: Int) {
        context.veloDataStore.edit { it[Keys.CONCURRENT_FRAGMENTS] = count.coerceIn(1, 8) }
    }

    suspend fun setDirectSegments(count: Int) {
        context.veloDataStore.edit { it[Keys.DIRECT_SEGMENTS] = count.coerceIn(1, 16) }
    }

    suspend fun setPerformanceMode(enabled: Boolean) {
        context.veloDataStore.edit {
            it[Keys.PERFORMANCE_MODE] = enabled
            if (enabled) {
                it[Keys.REDUCE_MOTION] = true
                it[Keys.MOTION_LEVEL] = MotionLevel.REDUCED.raw
                val curMax = it[Keys.MAX_CONCURRENT] ?: 3
                if (curMax > 2) it[Keys.MAX_CONCURRENT] = 2
            }
        }
    }

    suspend fun selectDownloadPresetProfile(profileId: String) {
        context.veloDataStore.edit { prefs ->
            val list = decodePresetProfiles(prefs[Keys.DOWNLOAD_PRESET_PROFILES])
            val chosen = list.firstOrNull { it.id == profileId } ?: return@edit
            prefs[Keys.SELECTED_PROFILE_ID] = chosen.id
            prefs[Keys.DEFAULT_MEDIA_TYPE] = chosen.mediaType.name
            prefs[Keys.DEFAULT_HEIGHT] = chosen.maxHeight
            prefs[Keys.DEFAULT_VIDEO_CONTAINER] = chosen.videoContainer.name
            prefs[Keys.DEFAULT_AUDIO] = chosen.audioFormat.name
            prefs[Keys.DEFAULT_AUDIO_BITRATE] = chosen.audioBitrateKbps
            prefs[Keys.DIRECT_SEGMENTS] = chosen.directSegments
            prefs[Keys.CONCURRENT_FRAGMENTS] = chosen.concurrentFragments
            prefs[Keys.GLOBAL_SPEED_LIMIT_KBPS] = chosen.speedLimitKbps
        }
    }

    suspend fun updateDownloadPresetProfile(profile: DownloadPresetProfile) {
        context.veloDataStore.edit { prefs ->
            val current = decodePresetProfiles(prefs[Keys.DOWNLOAD_PRESET_PROFILES]).toMutableList()
            val idx = current.indexOfFirst { it.id == profile.id }
            val sanitized = profile.copy(
                directSegments = profile.directSegments.coerceIn(1, 16),
                concurrentFragments = profile.concurrentFragments.coerceIn(1, 8),
                speedLimitKbps = profile.speedLimitKbps.coerceAtLeast(0)
            )
            if (idx >= 0) current[idx] = sanitized else current.add(sanitized)
            prefs[Keys.DOWNLOAD_PRESET_PROFILES] = json.encodeToString(current)
        }
    }

    suspend fun setMobileDataQuotaMb(quotaMb: Long) {
        context.veloDataStore.edit {
            it[Keys.MOBILE_DATA_QUOTA_MB] = quotaMb.coerceAtLeast(0L)
        }
    }

    suspend fun addMobileDataUsage(bytes: Long) {
        if (bytes <= 0L) return
        val currentMonth = Calendar.getInstance().let { it.get(Calendar.YEAR) * 100 + it.get(Calendar.MONTH) }
        context.veloDataStore.edit { prefs ->
            val storedMonth = prefs[Keys.MOBILE_DATA_RESET_MONTH] ?: 0
            val base = if (storedMonth == currentMonth) (prefs[Keys.MOBILE_DATA_USED_BYTES] ?: 0L) else 0L
            prefs[Keys.MOBILE_DATA_RESET_MONTH] = currentMonth
            prefs[Keys.MOBILE_DATA_USED_BYTES] = base + bytes
        }
    }

    suspend fun resetMobileDataUsage() {
        val currentMonth = Calendar.getInstance().let { it.get(Calendar.YEAR) * 100 + it.get(Calendar.MONTH) }
        context.veloDataStore.edit {
            it[Keys.MOBILE_DATA_RESET_MONTH] = currentMonth
            it[Keys.MOBILE_DATA_USED_BYTES] = 0L
        }
    }

    suspend fun setPrivateVaultBiometricLock(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.PRIVATE_VAULT_BIOMETRIC] = enabled }
    }

    suspend fun setIncognitoModeDefault(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.INCOGNITO_DEFAULT] = enabled }
    }

    suspend fun setTrashRetentionDays(days: Int) {
        context.veloDataStore.edit { it[Keys.TRASH_RETENTION_DAYS] = days.coerceIn(7, 90) }
    }

    suspend fun setDriveAccount(email: String, displayName: String, avatarUrl: String) {
        context.veloDataStore.edit {
            it[Keys.DRIVE_EMAIL] = email.trim()
            it[Keys.DRIVE_NAME] = displayName.trim()
            it[Keys.DRIVE_AVATAR] = avatarUrl.trim()
        }
    }

    suspend fun clearDriveAccount() {
        context.veloDataStore.edit {
            it.remove(Keys.DRIVE_EMAIL)
            it.remove(Keys.DRIVE_NAME)
            it.remove(Keys.DRIVE_AVATAR)
        }
    }

    suspend fun setDriveBackupConfig(
        autoEnabled: Boolean,
        schedule: GoogleDriveBackupSchedule,
        wifiOnly: Boolean,
        restoreMode: GoogleDriveRestoreMode,
        includeEncryptedCookies: Boolean
    ) {
        context.veloDataStore.edit {
            it[Keys.DRIVE_AUTO_BACKUP] = autoEnabled
            it[Keys.DRIVE_SCHEDULE] = schedule.name
            it[Keys.DRIVE_WIFI_ONLY] = wifiOnly
            it[Keys.DRIVE_RESTORE_MODE] = restoreMode.name
            it[Keys.DRIVE_INCLUDE_COOKIES] = includeEncryptedCookies
        }
    }

    suspend fun recordDriveBackupSuccess(timestampMs: Long, bytes: Long) {
        context.veloDataStore.edit {
            it[Keys.DRIVE_LAST_BACKUP_MS] = timestampMs
            it[Keys.DRIVE_LAST_BACKUP_BYTES] = bytes.coerceAtLeast(0L)
        }
    }

    suspend fun setFileProfile(profile: FileTypeProfile) {
        context.veloDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[Keys.FILE_TYPE_PROFILES]).toMutableMap()
            current[profile.category] = profile.copy(
                segments = profile.segments.coerceIn(1, 16),
                speedLimitKbps = profile.speedLimitKbps.coerceAtLeast(0),
                subfolder = profile.subfolder.trim().ifBlank { profile.category.defaultSubfolder },
                filenameTemplate = profile.filenameTemplate.trim().ifBlank { "{title}" }
            )
            prefs[Keys.FILE_TYPE_PROFILES] = json.encodeToString(current.values.toList())
        }
    }

    suspend fun setNetworkTuning(
        maxConnectionsPerHost: Int,
        connectTimeoutSec: Int,
        readTimeoutSec: Int,
        maxRetries: Int,
        maxRedirects: Int
    ) {
        context.veloDataStore.edit {
            it[Keys.MAX_CONNECTIONS_PER_HOST] = maxConnectionsPerHost.coerceIn(1, 16)
            it[Keys.CONNECT_TIMEOUT_SEC] = connectTimeoutSec.coerceIn(5, 120)
            it[Keys.READ_TIMEOUT_SEC] = readTimeoutSec.coerceIn(5, 180)
            it[Keys.MAX_RETRIES] = maxRetries.coerceIn(1, 30)
            it[Keys.MAX_REDIRECTS] = maxRedirects.coerceIn(1, 20)
        }
    }

    suspend fun setUserAgent(preset: UserAgentPreset, customUa: String) {
        context.veloDataStore.edit {
            it[Keys.USER_AGENT_PRESET] = preset.name
            it[Keys.CUSTOM_USER_AGENT] = customUa.trim()
        }
    }

    suspend fun setTorrentSettings(wifiOnly: Boolean, maxActive: Int, seedAfterFinish: Boolean) {
        context.veloDataStore.edit {
            it[Keys.TORRENT_WIFI_ONLY] = wifiOnly
            it[Keys.TORRENT_MAX_ACTIVE] = maxActive.coerceIn(1, 3)
            it[Keys.TORRENT_SEED_AFTER_FINISH] = seedAfterFinish
        }
    }

    suspend fun setLastSuccessfulClient(client: String?, useCookies: Boolean) {
        context.veloDataStore.edit {
            it[Keys.LAST_SUCCESS_CLIENT_SET] = true
            it[Keys.LAST_SUCCESS_CLIENT] = client.orEmpty()
            it[Keys.LAST_SUCCESS_CLIENT_COOKIES] = useCookies
        }
    }

    suspend fun getLastSuccessfulClientPair(): Pair<Boolean, Pair<String?, Boolean>> {
        val prefs = context.veloDataStore.data.first()
        val isSet = prefs[Keys.LAST_SUCCESS_CLIENT_SET] ?: false
        val client = prefs[Keys.LAST_SUCCESS_CLIENT]?.takeIf { it.isNotBlank() }
        val cookies = prefs[Keys.LAST_SUCCESS_CLIENT_COOKIES] ?: false
        return isSet to (client to cookies)
    }

    suspend fun addRecentLink(link: RecentCaptureLink) {
        context.veloDataStore.edit { prefs ->
            val existing = runCatching {
                val raw = prefs[Keys.RECENT_LINKS].orEmpty()
                if (raw.isBlank()) emptyList()
                else json.decodeFromString<List<RecentCaptureLink>>(raw)
            }.getOrDefault(emptyList())

            val updated = (listOf(link) + existing.filterNot { it.url == link.url }).take(5)
            prefs[Keys.RECENT_LINKS] = json.encodeToString(updated)
        }
    }

    suspend fun clearRecentLinks() {
        context.veloDataStore.edit { it.remove(Keys.RECENT_LINKS) }
    }

    suspend fun resetAppearanceDefaults() {
        context.veloDataStore.edit {
            it[Keys.LANGUAGE] = defaultDeviceAppLanguage().name
            it[Keys.THEME_MODE] = ThemeMode.SOFT_DARK.name
            it[Keys.REDUCE_MOTION] = false
            it[Keys.PERFORMANCE_MODE] = false
        }
    }

    suspend fun resetDownloadDefaults() {
        context.veloDataStore.edit {
            it[Keys.MAX_CONCURRENT] = 3
            it[Keys.DEFAULT_MEDIA_TYPE] = MediaType.VIDEO.name
            it[Keys.DEFAULT_HEIGHT] = 720
            it[Keys.DEFAULT_AUDIO] = AudioFormat.M4A.name
            it[Keys.REMEMBER_CAPTURE] = true
            it[Keys.DEFAULT_VIDEO_CONTAINER] = VideoContainer.MP4.name
            it[Keys.DEFAULT_AUDIO_BITRATE] = 192
            it[Keys.EMBED_ARTWORK] = true
            it[Keys.FILENAME_TEMPLATE] = "{title}"
            it[Keys.AUTO_SUBFOLDER_PLATFORM] = false
            it[Keys.SMART_QUALITY_ENABLED] = true
            it[Keys.CONCURRENT_FRAGMENTS] = 4
            it[Keys.DIRECT_SEGMENTS] = 8
            it.remove(Keys.FILE_TYPE_PROFILES)
            it.remove(Keys.DOWNLOAD_PRESET_PROFILES)
            it[Keys.SELECTED_PROFILE_ID] = "fast"
        }
    }

    suspend fun resetNetworkDefaults() {
        context.veloDataStore.edit {
            it[Keys.WIFI_ONLY] = false
            it[Keys.CONFIRM_BEFORE_DOWNLOAD] = false
            it[Keys.GLOBAL_SPEED_LIMIT_KBPS] = 0
            it[Keys.SCHEDULE_CHARGING_ONLY] = false
            it[Keys.MAX_CONNECTIONS_PER_HOST] = 8
            it[Keys.CONNECT_TIMEOUT_SEC] = 20
            it[Keys.READ_TIMEOUT_SEC] = 35
            it[Keys.MAX_RETRIES] = 10
            it[Keys.MAX_REDIRECTS] = 10
            it[Keys.USER_AGENT_PRESET] = UserAgentPreset.DESKTOP.name
            it[Keys.CUSTOM_USER_AGENT] = ""
            it[Keys.TORRENT_WIFI_ONLY] = true
            it[Keys.TORRENT_MAX_ACTIVE] = 3
            it[Keys.TORRENT_SEED_AFTER_FINISH] = false
            it[Keys.MOBILE_DATA_QUOTA_MB] = 0L
        }
    }

    suspend fun exportSnapshot(): PreferencesBackupSnapshot {
        val current = preferences.first()
        return PreferencesBackupSnapshot(
            language = current.language.name,
            themeMode = current.themeMode.name,
            reduceMotion = current.reduceMotion,
            maxConcurrentDownloads = current.maxConcurrentDownloads,
            defaultMediaType = current.defaultMediaType.name,
            defaultMaxHeight = current.defaultMaxHeight,
            defaultAudioFormat = current.defaultAudioFormat.name,
            preferredSubtitleLang = current.preferredSubtitleLang,
            rememberCaptureChoices = current.rememberCaptureChoices,
            wifiOnly = current.wifiOnly,
            confirmBeforeDownload = current.confirmBeforeDownload,
            defaultVideoContainer = current.defaultVideoContainer.name,
            defaultAudioBitrateKbps = current.defaultAudioBitrateKbps,
            embedArtwork = current.embedArtwork,
            filenameTemplate = current.filenameTemplate,
            autoSubfolderByPlatform = current.autoSubfolderByPlatform,
            globalSpeedLimitKbps = current.globalSpeedLimitKbps,
            scheduleChargingOnly = current.scheduleChargingOnly,
            smartQualityEnabled = current.smartQualityEnabled,
            hideInRecents = current.hideInRecents,
            concurrentFragments = current.concurrentFragments,
            directSegments = current.directSegments,
            fileTypeProfilesJson = json.encodeToString(current.fileTypeProfiles.values.toList()),
            maxConnectionsPerHost = current.maxConnectionsPerHost,
            connectTimeoutSec = current.connectTimeoutSec,
            readTimeoutSec = current.readTimeoutSec,
            maxRetries = current.maxRetries,
            maxRedirects = current.maxRedirects,
            userAgentPreset = current.userAgentPreset.name,
            customUserAgent = current.customUserAgent,
            torrentWifiOnly = current.torrentWifiOnly,
            torrentMaxActive = current.torrentMaxActive,
            torrentSeedAfterFinish = current.torrentSeedAfterFinish,
            performanceMode = current.performanceMode,
            selectedProfileId = current.selectedProfileId,
            downloadPresetProfilesJson = json.encodeToString(current.downloadPresetProfiles),
            mobileDataQuotaMb = current.mobileDataQuotaMb,
            trashRetentionDays = current.trashRetentionDays,
            privateVaultBiometricLock = current.privateVaultBiometricLock,
            incognitoModeDefault = current.incognitoModeDefault
        )
    }

    suspend fun importSnapshot(snap: PreferencesBackupSnapshot) {
        context.veloDataStore.edit {
            it[Keys.LANGUAGE] = snap.language
            it[Keys.THEME_MODE] = snap.themeMode
            it[Keys.REDUCE_MOTION] = snap.reduceMotion
            it[Keys.MAX_CONCURRENT] = snap.maxConcurrentDownloads.coerceIn(1, 20)
            it[Keys.DEFAULT_MEDIA_TYPE] = snap.defaultMediaType
            it[Keys.DEFAULT_HEIGHT] = snap.defaultMaxHeight
            it[Keys.DEFAULT_AUDIO] = snap.defaultAudioFormat
            it[Keys.PREFERRED_SUBTITLE] = snap.preferredSubtitleLang.orEmpty()
            it[Keys.REMEMBER_CAPTURE] = snap.rememberCaptureChoices
            it[Keys.WIFI_ONLY] = snap.wifiOnly
            it[Keys.CONFIRM_BEFORE_DOWNLOAD] = snap.confirmBeforeDownload
            it[Keys.DEFAULT_VIDEO_CONTAINER] = snap.defaultVideoContainer
            it[Keys.DEFAULT_AUDIO_BITRATE] = snap.defaultAudioBitrateKbps
            it[Keys.EMBED_ARTWORK] = snap.embedArtwork
            it[Keys.FILENAME_TEMPLATE] = snap.filenameTemplate.ifBlank { "{title}" }
            it[Keys.AUTO_SUBFOLDER_PLATFORM] = snap.autoSubfolderByPlatform
            it[Keys.GLOBAL_SPEED_LIMIT_KBPS] = snap.globalSpeedLimitKbps.coerceAtLeast(0)
            it[Keys.SCHEDULE_CHARGING_ONLY] = snap.scheduleChargingOnly
            it[Keys.SMART_QUALITY_ENABLED] = snap.smartQualityEnabled
            it[Keys.HIDE_IN_RECENTS] = snap.hideInRecents
            it[Keys.CONCURRENT_FRAGMENTS] = snap.concurrentFragments.coerceIn(1, 8)
            it[Keys.DIRECT_SEGMENTS] = snap.directSegments.coerceIn(1, 16)
            if (snap.fileTypeProfilesJson.isNotBlank()) {
                it[Keys.FILE_TYPE_PROFILES] = snap.fileTypeProfilesJson
            }
            it[Keys.MAX_CONNECTIONS_PER_HOST] = snap.maxConnectionsPerHost.coerceIn(1, 16)
            it[Keys.CONNECT_TIMEOUT_SEC] = snap.connectTimeoutSec.coerceIn(5, 120)
            it[Keys.READ_TIMEOUT_SEC] = snap.readTimeoutSec.coerceIn(5, 180)
            it[Keys.MAX_RETRIES] = snap.maxRetries.coerceIn(1, 30)
            it[Keys.MAX_REDIRECTS] = snap.maxRedirects.coerceIn(1, 20)
            it[Keys.USER_AGENT_PRESET] = snap.userAgentPreset
            it[Keys.CUSTOM_USER_AGENT] = snap.customUserAgent
            it[Keys.TORRENT_WIFI_ONLY] = snap.torrentWifiOnly
            it[Keys.TORRENT_MAX_ACTIVE] = snap.torrentMaxActive.coerceIn(1, 3)
            it[Keys.TORRENT_SEED_AFTER_FINISH] = snap.torrentSeedAfterFinish
            it[Keys.PERFORMANCE_MODE] = snap.performanceMode
            it[Keys.SELECTED_PROFILE_ID] = snap.selectedProfileId.ifBlank { "fast" }
            if (snap.downloadPresetProfilesJson.isNotBlank()) {
                it[Keys.DOWNLOAD_PRESET_PROFILES] = snap.downloadPresetProfilesJson
            }
            it[Keys.MOBILE_DATA_QUOTA_MB] = snap.mobileDataQuotaMb.coerceAtLeast(0L)
            it[Keys.TRASH_RETENTION_DAYS] = snap.trashRetentionDays.coerceIn(1, 90)
            it[Keys.PRIVATE_VAULT_BIOMETRIC] = snap.privateVaultBiometricLock
            it[Keys.INCOGNITO_DEFAULT] = snap.incognitoModeDefault
            it[Keys.ONBOARDING_COMPLETED] = true
        }
    }
}
