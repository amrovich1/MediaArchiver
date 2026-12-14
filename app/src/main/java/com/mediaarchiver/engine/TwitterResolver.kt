package com.mediaarchiver.engine

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.floor
import kotlin.random.Random

data class TwitterVideoVariant(
    val url: String,
    val bitrate: Long,
    val contentType: String
)

data class TwitterResolveResult(
    val tweetId: String,
    val sourceUrl: String,
    val author: String,
    val text: String,
    val photoUrls: List<String>,
    val videoUrl: String?,
    val thumbnailUrl: String
)

object TwitterResolver {

    private const val TAG = "TwitterResolver"
    private val TWITTER_HOSTS = setOf(
        "x.com",
        "twitter.com",
        "mobile.twitter.com",
        "m.twitter.com",
        "fxtwitter.com",
        "vxtwitter.com",
        "fixupx.com",
        "fixvx.com",
        "twittpr.com"
    )
    private val STATUS_ID_REGEX = Regex("""/(?:i/web/)?status/(\d{5,22})(?:/photo/(\d+))?""", RegexOption.IGNORE_CASE)

    fun isTwitterHost(url: String): Boolean {
        val host = extractHost(url)
        return host in TWITTER_HOSTS || host.endsWith(".twitter.com") || host.endsWith(".x.com")
    }

    fun isDirectTwimgUrl(url: String): Boolean {
        val host = extractHost(url)
        return host == "pbs.twimg.com" || host == "video.twimg.com"
    }

    fun normalizeTwimgOriginalUrl(url: String): String {
        val host = extractHost(url)
        if (host != "pbs.twimg.com") return url
        return if (url.contains("name=", ignoreCase = true)) {
            url.replace(Regex("""([?&]name=)[^&]+""", RegexOption.IGNORE_CASE), "$1orig")
        } else if (url.contains('?')) {
            "$url&name=orig"
        } else {
            "$url?name=orig"
        }
    }

    fun extractTweetId(url: String): String? {
        if (!isTwitterHost(url)) return null
        val path = extractPath(url)
        return STATUS_ID_REGEX.find(path)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    /**
     * Exact react-tweet token computation:
     * ((Number(id) / 1e15) * Math.PI).toString(36).replace(/(0+|\.)/g, '')
     */
    fun computeSyndicationToken(tweetId: String): String {
        val numericId = tweetId.trim().toDoubleOrNull() ?: return randomAlphaNumericToken()
        if (numericId <= 0.0) return randomAlphaNumericToken()
        val raw = (numericId / 1e15) * Math.PI
        val base36 = doubleToBase36(raw)
        val cleaned = base36.replace("0", "").replace(".", "")
        return cleaned.ifBlank { randomAlphaNumericToken() }
    }

    private fun doubleToBase36(value: Double): String {
        if (!value.isFinite() || value < 0.0) return "1"
        val digits = "0123456789abcdefghijklmnopqrstuvwxyz"
        val intPart = floor(value).toLong()
        var frac = value - intPart
        val sb = StringBuilder()
        sb.append(intPart.toString(36))
        if (frac > 0.0) {
            sb.append('.')
            repeat(12) {
                if (frac <= 1e-12) return@repeat
                frac *= 36.0
                val idx = floor(frac).toInt().coerceIn(0, 35)
                sb.append(digits[idx])
                frac -= idx
            }
        }
        return sb.toString()
    }

    fun randomAlphaNumericToken(length: Int = 10): String {
        val chars = "123456789abcdefghijkmnopqrstuvwxyz"
        return buildString(length) {
            repeat(length) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    fun resolve(url: String, httpClient: OkHttpClient, traceLog: (String) -> Unit = {}): TwitterResolveResult? {
        val tweetId = extractTweetId(url) ?: return null
        val primaryToken = computeSyndicationToken(tweetId)

        // 1) Try react-tweet syndication with deterministic token
        val syndicationUrl = "https://cdn.syndication.twimg.com/tweet-result?id=$tweetId&token=$primaryToken"
        val body1 = fetchJson(httpClient, syndicationUrl)
        if (!body1.isNullOrBlank()) {
            logSafeJson("syndication", body1)
            val parsed = parseSyndicationOrFxJson(body1, url, tweetId)
            if (parsed != null && (parsed.photoUrls.isNotEmpty() || !parsed.videoUrl.isNullOrBlank())) {
                traceLog("Twitter syndication (token=$primaryToken) -> ok")
                return parsed
            }
        }
        traceLog("Twitter syndication (primary) empty or failed")

        // 2) Fallback: random token on syndication
        val fallbackToken = randomAlphaNumericToken()
        val body2 = fetchJson(httpClient, "https://cdn.syndication.twimg.com/tweet-result?id=$tweetId&token=$fallbackToken")
        if (!body2.isNullOrBlank()) {
            logSafeJson("syndication-retry", body2)
            val parsed = parseSyndicationOrFxJson(body2, url, tweetId)
            if (parsed != null && (parsed.photoUrls.isNotEmpty() || !parsed.videoUrl.isNullOrBlank())) {
                traceLog("Twitter syndication (random token) -> ok")
                return parsed
            }
        }
        traceLog("Twitter syndication (random token) empty or failed")

        // 3) Fallback: fxtwitter public API
        val body3 = fetchJson(httpClient, "https://api.fxtwitter.com/status/$tweetId")
        if (!body3.isNullOrBlank()) {
            logSafeJson("fxtwitter", body3)
            val parsed = parseSyndicationOrFxJson(body3, url, tweetId)
            if (parsed != null && (parsed.photoUrls.isNotEmpty() || !parsed.videoUrl.isNullOrBlank())) {
                traceLog("FxTwitter API -> ok")
                return parsed
            }
        }
        traceLog("FxTwitter API did not return media")
        return null
    }

    private fun logSafeJson(source: String, rawJson: String) {
        runCatching {
            Log.d(TAG, "[$source] JSON: ${rawJson.take(1500)}")
        }
    }

    private fun fetchJson(httpClient: OkHttpClient, targetUrl: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", DirectDownloader.DESKTOP_UA)
                .header("Accept", "application/json,text/plain,*/*")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull()
    }

    fun parseSyndicationOrFxJson(rawJson: String, sourceUrl: String, fallbackTweetId: String = ""): TwitterResolveResult? {
        return runCatching {
            val root = JSONObject(rawJson)
            // fxtwitter wraps tweet inside "tweet" object
            val tweetObj = root.optJSONObject("tweet") ?: root
            val id = tweetObj.optString("id_str").ifBlank {
                tweetObj.optString("id").ifBlank { fallbackTweetId }
            }

            val userObj = tweetObj.optJSONObject("user") ?: tweetObj.optJSONObject("author")
            val screenName = userObj?.optString("screen_name").orEmpty()
            val displayName = userObj?.optString("name").orEmpty()
            val author = when {
                screenName.isNotBlank() && displayName.isNotBlank() -> "$displayName (@$screenName)"
                screenName.isNotBlank() -> "@$screenName"
                displayName.isNotBlank() -> displayName
                else -> "X / Twitter"
            }

            val text = tweetObj.optString("text").trim()
            val photoUrls = LinkedHashSet<String>()
            val variants = ArrayList<TwitterVideoVariant>()
            var thumbUrl = ""

            // Syndication photos[]
            tweetObj.optJSONArray("photos")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val u = item.optString("url")
                    if (u.isNotBlank()) photoUrls.add(normalizeTwimgOriginalUrl(u))
                }
            }

            // Syndication mediaDetails[]
            tweetObj.optJSONArray("mediaDetails")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val mediaType = item.optString("type").lowercase(Locale.US)
                    val mediaHttps = item.optString("media_url_https").ifBlank { item.optString("media_url") }
                    if (mediaHttps.isNotBlank()) {
                        if (mediaType == "photo" || mediaType.isBlank()) {
                            photoUrls.add(normalizeTwimgOriginalUrl(mediaHttps))
                        } else if (thumbUrl.isBlank()) {
                            thumbUrl = mediaHttps
                        }
                    }
                    item.optJSONObject("video_info")?.optJSONArray("variants")?.let { vArr ->
                        collectVariants(vArr, variants)
                    }
                }
            }

            // Syndication top-level video.variants[]
            tweetObj.optJSONObject("video")?.let { vObj ->
                if (thumbUrl.isBlank()) {
                    thumbUrl = vObj.optString("poster").ifBlank { vObj.optString("thumbnail_url") }
                }
                vObj.optJSONArray("variants")?.let { vArr ->
                    collectVariants(vArr, variants)
                }
            }

            // fxtwitter media.photos[] and media.videos[]
            tweetObj.optJSONObject("media")?.let { mediaObj ->
                mediaObj.optJSONArray("photos")?.let { pArr ->
                    for (i in 0 until pArr.length()) {
                        val p = pArr.optJSONObject(i) ?: continue
                        val u = p.optString("url")
                        if (u.isNotBlank()) photoUrls.add(normalizeTwimgOriginalUrl(u))
                    }
                }
                mediaObj.optJSONArray("videos")?.let { vArr ->
                    for (i in 0 until vArr.length()) {
                        val v = vArr.optJSONObject(i) ?: continue
                        if (thumbUrl.isBlank()) thumbUrl = v.optString("thumbnail_url")
                        val direct = v.optString("url")
                        if (direct.isNotBlank()) {
                            variants.add(TwitterVideoVariant(direct, bitrate = 1L, contentType = "video/mp4"))
                        }
                        v.optJSONArray("variants")?.let { innerArr ->
                            collectVariants(innerArr, variants)
                        }
                    }
                }
                mediaObj.optJSONArray("all")?.let { allArr ->
                    for (i in 0 until allArr.length()) {
                        val item = allArr.optJSONObject(i) ?: continue
                        when (item.optString("type").lowercase(Locale.US)) {
                            "photo" -> item.optString("url").takeIf { it.isNotBlank() }?.let {
                                photoUrls.add(normalizeTwimgOriginalUrl(it))
                            }
                            "video", "gif" -> {
                                if (thumbUrl.isBlank()) thumbUrl = item.optString("thumbnail_url")
                                item.optString("url").takeIf { it.isNotBlank() }?.let {
                                    variants.add(TwitterVideoVariant(it, bitrate = 1L, contentType = "video/mp4"))
                                }
                                item.optJSONArray("variants")?.let { collectVariants(it, variants) }
                            }
                        }
                    }
                }
            }

            val bestVideo = variants
                .filter { it.url.isNotBlank() }
                .sortedWith(
                    compareByDescending<TwitterVideoVariant> {
                        it.contentType.contains("mp4", ignoreCase = true) ||
                            it.url.contains(".mp4", ignoreCase = true)
                    }.thenByDescending { it.bitrate }
                )
                .firstOrNull()
                ?.url

            val finalThumb = thumbUrl.ifBlank { photoUrls.firstOrNull().orEmpty() }

            TwitterResolveResult(
                tweetId = id,
                sourceUrl = sourceUrl,
                author = author,
                text = text,
                photoUrls = photoUrls.toList(),
                videoUrl = bestVideo,
                thumbnailUrl = finalThumb
            )
        }.getOrNull()
    }

    private fun collectVariants(arr: JSONArray, out: MutableList<TwitterVideoVariant>) {
        for (i in 0 until arr.length()) {
            val v = arr.optJSONObject(i) ?: continue
            val src = v.optString("src").ifBlank { v.optString("url") }
            if (src.isBlank()) continue
            val type = v.optString("type").ifBlank { v.optString("content_type") }
            val bitrate = v.optLong("bitrate", 0L)
            out.add(TwitterVideoVariant(url = src, bitrate = bitrate, contentType = type))
        }
    }

    private fun extractHost(url: String): String {
        val afterScheme = url.substringAfter("://", url)
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val hostPort = authority.substringAfter('@')
        return hostPort.substringBefore(':').lowercase(Locale.US).removePrefix("www.")
    }

    private fun extractPath(url: String): String {
        val afterScheme = url.substringAfter("://", url)
        val slash = afterScheme.indexOf('/')
        if (slash < 0) return ""
        return afterScheme.substring(slash).substringBefore('?').substringBefore('#')
    }
}
