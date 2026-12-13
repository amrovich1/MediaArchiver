package com.mediaarchiver.engine

import android.os.Build
import com.mediaarchiver.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val releaseNotes: String,
        val downloadUrl: String
    ) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdater {

    fun checkForUpdate(): UpdateCheckResult {
        val current = BuildConfig.VERSION_NAME
        val repo = BuildConfig.GITHUB_REPO
        val endpoint = "https://api.github.com/repos/$repo/releases/latest"

        return try {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Velo-Android/$current")
            }

            val code = conn.responseCode
            if (code == 404) {
                return UpdateCheckResult.UpToDate(current)
            }
            if (code !in 200..299) {
                return UpdateCheckResult.Error("HTTP $code")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)

            val rawTag = json.optString("tag_name", "").ifBlank { json.optString("name", "") }
            val cleanRemote = normalizeVersion(rawTag)
            val notes = json.optString("body", "").trim()
            val htmlUrl = json.optString("html_url", "https://github.com/$repo/releases")

            val apkAssets = mutableListOf<Pair<String, String>>()
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val url = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                        apkAssets += name to url
                    }
                }
            }

            val preferredAbiUrl = Build.SUPPORTED_ABIS.firstNotNullOfOrNull { abi ->
                apkAssets.firstOrNull { (name, _) -> name.contains(abi, ignoreCase = true) }?.second
            }
            val targetUrl = preferredAbiUrl ?: apkAssets.firstOrNull()?.second ?: htmlUrl

            if (cleanRemote.isNotBlank() && isNewerVersion(cleanRemote, normalizeVersion(current))) {
                UpdateCheckResult.UpdateAvailable(
                    currentVersion = current,
                    latestVersion = cleanRemote,
                    releaseNotes = notes,
                    downloadUrl = targetUrl
                )
            } else {
                UpdateCheckResult.UpToDate(current)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message?.take(120) ?: "Network error")
        }
    }

    private fun normalizeVersion(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V")
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val cParts = current.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}
