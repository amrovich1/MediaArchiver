package com.mediaarchiver.security

import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class DohProviderMode(val label: String, val endpoint: String) {
    SYSTEM("System DNS", ""),
    CLOUDFLARE("Cloudflare DoH", "https://1.1.1.1/dns-query"),
    QUAD9("Quad9 DoH", "https://9.9.9.9:5053/dns-query")
}

/**
 * Configurable DNS-over-HTTPS resolver supporting Cloudflare (1.1.1.1) and Quad9 (9.9.9.9),
 * with safe fallback to System DNS when DoH is disabled or unreachable.
 */
object VeloNetworkSecurity {

    @Volatile
    var activeDohMode: DohProviderMode = DohProviderMode.SYSTEM

    private data class CachedDns(val addresses: List<InetAddress>, val expiresAtMs: Long)
    private val dnsCache = ConcurrentHashMap<String, CachedDns>()

    private val bootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .dns(Dns.SYSTEM)
            .build()
    }

    val configurableDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val mode = activeDohMode
            if (mode == DohProviderMode.SYSTEM || hostname.equals("1.1.1.1", true) || hostname.equals("9.9.9.9", true)) {
                return Dns.SYSTEM.lookup(hostname)
            }
            val cached = dnsCache[hostname]
            val now = System.currentTimeMillis()
            if (cached != null && cached.expiresAtMs > now && cached.addresses.isNotEmpty()) {
                return cached.addresses
            }
            val resolved = runCatching { queryDohJson(hostname, mode) }.getOrNull()
            if (!resolved.isNullOrEmpty()) {
                dnsCache[hostname] = CachedDns(resolved, now + 120_000L)
                return resolved
            }
            return Dns.SYSTEM.lookup(hostname)
        }
    }

    private fun queryDohJson(hostname: String, mode: DohProviderMode): List<InetAddress> {
        val url = when (mode) {
            DohProviderMode.CLOUDFLARE -> "https://1.1.1.1/dns-query?name=$hostname&type=A"
            DohProviderMode.QUAD9 -> "https://dns.quad9.net:5053/dns-query?name=$hostname&type=A"
            DohProviderMode.SYSTEM -> return Dns.SYSTEM.lookup(hostname)
        }
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-json")
            .get()
            .build()
        bootstrapClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw UnknownHostException(hostname)
            val json = JSONObject(resp.body?.string().orEmpty())
            val answers = json.optJSONArray("Answer") ?: return emptyList()
            val out = ArrayList<InetAddress>()
            for (i in 0 until answers.length()) {
                val ans = answers.optJSONObject(i) ?: continue
                if (ans.optInt("type", 0) == 1) {
                    val ip = ans.optString("data", "").trim()
                    if (ip.isNotBlank()) {
                        runCatching { out.add(InetAddress.getByName(ip)) }
                    }
                }
            }
            return out
        }
    }
}
