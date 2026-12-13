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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.veloDataStore: DataStore<Preferences> by preferencesDataStore(name = "velo_settings")

enum class AppLanguage {
    ARABIC,
    ENGLISH,
    SYSTEM
}

enum class ThemeMode {
    CALM_DARK,
    LIGHT,
    SYSTEM
}

data class UserPreferences(
    val language: AppLanguage = AppLanguage.ARABIC,
    val themeMode: ThemeMode = ThemeMode.CALM_DARK,
    val maxConcurrentDownloads: Int = 1,
    val defaultMediaType: MediaType = MediaType.VIDEO,
    val defaultMaxHeight: Int = 720,
    val defaultAudioFormat: AudioFormat = AudioFormat.M4A,
    val preferredSubtitleLang: String? = null,
    val rememberCaptureChoices: Boolean = true,
    val wifiOnly: Boolean = false,
    val confirmBeforeDownload: Boolean = false,
    val engineVersion: String = ""
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent")
        val DEFAULT_MEDIA_TYPE = stringPreferencesKey("default_media_type")
        val DEFAULT_HEIGHT = intPreferencesKey("default_height")
        val DEFAULT_AUDIO = stringPreferencesKey("default_audio")
        val PREFERRED_SUBTITLE = stringPreferencesKey("preferred_subtitle")
        val REMEMBER_CAPTURE = booleanPreferencesKey("remember_capture_choices")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val CONFIRM_BEFORE_DOWNLOAD = booleanPreferencesKey("confirm_before_download")
        val ENGINE_VERSION = stringPreferencesKey("engine_version")
    }

    val preferences: Flow<UserPreferences> = context.veloDataStore.data.map { prefs ->
        UserPreferences(
            language = runCatching {
                AppLanguage.valueOf(prefs[Keys.LANGUAGE] ?: AppLanguage.ARABIC.name)
            }.getOrDefault(AppLanguage.ARABIC),
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.CALM_DARK.name)
            }.getOrDefault(ThemeMode.CALM_DARK),
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 1).coerceIn(1, 3),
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
            engineVersion = prefs[Keys.ENGINE_VERSION] ?: ""
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.veloDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.veloDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setMaxConcurrentDownloads(count: Int) {
        context.veloDataStore.edit { it[Keys.MAX_CONCURRENT] = count.coerceIn(1, 3) }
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
}
