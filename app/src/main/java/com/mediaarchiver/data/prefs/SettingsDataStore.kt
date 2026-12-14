package com.mediaarchiver.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.VideoContainer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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
            if (raw.isNullOrBlank() || raw == "CALM_DARK") return SOFT_DARK
            return runCatching { valueOf(raw) }.getOrDefault(SOFT_DARK)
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
    val language: String = AppLanguage.ARABIC.name,
    val themeMode: String = ThemeMode.SOFT_DARK.name,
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
    val directSegments: Int = 8
)

data class UserPreferences(
    val language: AppLanguage = AppLanguage.ARABIC,
    val themeMode: ThemeMode = ThemeMode.SOFT_DARK,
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
    val lastSuccessClientCookies: Boolean = false
)

class SettingsDataStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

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
    }

    val preferences: Flow<UserPreferences> = context.veloDataStore.data.map { prefs ->
        val recents = runCatching {
            val raw = prefs[Keys.RECENT_LINKS].orEmpty()
            if (raw.isBlank()) emptyList()
            else json.decodeFromString<List<RecentCaptureLink>>(raw)
        }.getOrDefault(emptyList())

        val hasStoredClient = prefs[Keys.LAST_SUCCESS_CLIENT_SET] ?: false
        val storedClient = if (hasStoredClient) {
            prefs[Keys.LAST_SUCCESS_CLIENT]?.takeIf { it.isNotBlank() }
        } else null

        UserPreferences(
            language = runCatching {
                AppLanguage.valueOf(prefs[Keys.LANGUAGE] ?: AppLanguage.ARABIC.name)
            }.getOrDefault(AppLanguage.ARABIC),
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
            lastSuccessClientCookies = prefs[Keys.LAST_SUCCESS_CLIENT_COOKIES] ?: false
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.veloDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.veloDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.veloDataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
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
            it[Keys.LANGUAGE] = AppLanguage.ARABIC.name
            it[Keys.THEME_MODE] = ThemeMode.SOFT_DARK.name
            it[Keys.REDUCE_MOTION] = false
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
        }
    }

    suspend fun resetNetworkDefaults() {
        context.veloDataStore.edit {
            it[Keys.WIFI_ONLY] = false
            it[Keys.CONFIRM_BEFORE_DOWNLOAD] = false
            it[Keys.GLOBAL_SPEED_LIMIT_KBPS] = 0
            it[Keys.SCHEDULE_CHARGING_ONLY] = false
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
            directSegments = current.directSegments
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
            it[Keys.ONBOARDING_COMPLETED] = true
        }
    }
}
