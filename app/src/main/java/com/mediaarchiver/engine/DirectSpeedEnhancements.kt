package com.mediaarchiver.engine

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import javax.net.SocketFactory
import kotlin.concurrent.withLock

/**
 * Aggregate token-bucket bandwidth limiter shared across concurrent download threads.
 */
object GlobalSpeedLimiter {
    @Volatile
    private var maxBytesPerSec: Long = 0L

    private val lock = ReentrantLock()
    private var availableTokens: Double = 0.0
    private var lastRefillNs: Long = System.nanoTime()

    fun setGlobalLimitKbps(kbps: Int) {
        lock.withLock {
            maxBytesPerSec = if (kbps <= 0) 0L else kbps.toLong() * 1024L
            availableTokens = maxBytesPerSec.toDouble()
            lastRefillNs = System.nanoTime()
        }
    }

    fun currentLimitKbps(): Int = (maxBytesPerSec / 1024L).toInt()

    fun acquire(bytes: Int) {
        val rate = maxBytesPerSec
        if (rate <= 0L || bytes <= 0) return

        while (true) {
            val sleepMs: Long
            lock.withLock {
                val r = maxBytesPerSec
                if (r <= 0L) return
                val now = System.nanoTime()
                val elapsedSec = ((now - lastRefillNs).coerceAtLeast(0L)) / 1_000_000_000.0
                if (elapsedSec > 0.0) {
                    availableTokens = minOf(r.toDouble() * 1.5, availableTokens + elapsedSec * r)
                    lastRefillNs = now
                }
                if (availableTokens >= bytes) {
                    availableTokens -= bytes
                    return
                }
                val deficit = bytes - availableTokens
                sleepMs = ((deficit / r) * 1000.0).toLong().coerceIn(5L, 250L)
            }
            try {
                Thread.sleep(sleepMs)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            }
        }
    }
}

/**
 * Dynamic work-stealing byte range coordinator.
 * When a fast segment worker finishes early and another worker still has >= 1 MiB remaining,
 * the coordinator splits the slowest remaining range in half so idle connections accelerate completion.
 */
class WorkStealingRangeCoordinator(
    private val minStealRemainingBytes: Long = 1024L * 1024L // 1 MiB threshold
) {
    data class SlotState(
        val id: Long,
        val startByte: Long,
        val endByte: AtomicLong,
        val currentOffset: AtomicLong,
        val completed: AtomicBoolean
    )

    private val stealLock = ReentrantLock()
    private val slots = mutableListOf<SlotState>()
    private val nextSyntheticId = AtomicLong(-1000L)

    fun registerSlot(
        id: Long,
        startByte: Long,
        endByte: Long,
        currentOffset: AtomicLong,
        completed: AtomicBoolean
    ) {
        stealLock.withLock {
            slots.add(
                SlotState(
                    id = id,
                    startByte = startByte,
                    endByte = AtomicLong(endByte),
                    currentOffset = currentOffset,
                    completed = completed
                )
            )
        }
    }

    /**
     * Attempts to steal the tail half of the busiest unfinished slot.
     * Returns null when no slot has enough remaining bytes to split efficiently.
     */
    fun tryStealWork(): SlotState? {
        return stealLock.withLock {
            var bestVictim: SlotState? = null
            var bestRemaining = 0L

            for (slot in slots) {
                if (slot.completed.get()) continue
                val end = slot.endByte.get()
                if (end < 0L) continue
                val curr = slot.currentOffset.get()
                val remaining = (end - curr) + 1L
                if (remaining >= minStealRemainingBytes && remaining > bestRemaining) {
                    bestRemaining = remaining
                    bestVictim = slot
                }
            }

            val victim = bestVictim ?: return@withLock null
            val victimCurr = victim.currentOffset.get()
            val victimEnd = victim.endByte.get()
            val remaining = (victimEnd - victimCurr) + 1L
            if (remaining < minStealRemainingBytes) return@withLock null

            // Leave lower half to current worker; steal upper half starting at aligned boundary
            val stolenStart = victimCurr + (remaining / 2L)
            if (stolenStart <= victimCurr || stolenStart > victimEnd) return@withLock null

            val newVictimEnd = stolenStart - 1L
            victim.endByte.set(newVictimEnd)

            val stolenSlot = SlotState(
                id = nextSyntheticId.getAndDecrement(),
                startByte = stolenStart,
                endByte = AtomicLong(victimEnd),
                currentOffset = AtomicLong(stolenStart),
                completed = AtomicBoolean(false)
            )
            slots.add(stolenSlot)
            stolenSlot
        }
    }
}

/**
 * Per-host adaptive circuit breaker to back off smoothly on HTTP 429 / 503 storms.
 */
object HostCircuitBreaker {
    private data class HostState(
        val consecutiveFailures: Int = 0,
        val openUntilMs: Long = 0L
    )

    private val hostMap = ConcurrentHashMap<String, HostState>()

    fun recordSuccess(rawHostOrUrl: String) {
        val host = normalizeHost(rawHostOrUrl)
        if (host.isBlank()) return
        hostMap.remove(host)
    }

    fun recordFailure(rawHostOrUrl: String, httpCode: Int = 0, nowMs: Long = System.currentTimeMillis()) {
        val host = normalizeHost(rawHostOrUrl)
        if (host.isBlank()) return
        val weight = if (httpCode == 429 || httpCode == 503) 2 else 1
        hostMap.compute(host) { _, prev ->
            val failures = (prev?.consecutiveFailures ?: 0) + weight
            val openDuration = if (failures >= 3) {
                val shift = (failures - 3).coerceIn(0, 4)
                minOf(60_000L, 4_000L * (1L shl shift))
            } else 0L
            HostState(
                consecutiveFailures = failures,
                openUntilMs = if (openDuration > 0L) nowMs + openDuration else 0L
            )
        }
    }

    fun canProceed(rawHostOrUrl: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        return cooldownRemainingMs(rawHostOrUrl, nowMs) <= 0L
    }

    fun cooldownRemainingMs(rawHostOrUrl: String, nowMs: Long = System.currentTimeMillis()): Long {
        val host = normalizeHost(rawHostOrUrl)
        if (host.isBlank()) return 0L
        val state = hostMap[host] ?: return 0L
        return (state.openUntilMs - nowMs).coerceAtLeast(0L)
    }

    fun resetAll() {
        hostMap.clear()
    }

    private fun normalizeHost(input: String): String {
        val trimmed = input.trim().lowercase(Locale.US)
        if (!trimmed.contains("://")) return trimmed.substringBefore(':').removePrefix("www.")
        val after = trimmed.substringAfter("://").substringBefore('/').substringBefore('?')
        return after.substringAfter('@').substringBefore(':').removePrefix("www.")
    }
}

/**
 * Probes device memory & CPU count to tune buffer allocation and segment fan-out safely.
 */
object DeviceMemoryProfiler {
    data class Profile(
        val availableRamMb: Int,
        val totalRamMb: Int,
        val cpuCores: Int,
        val recommendedBufferBytes: Int
    )

    fun capture(context: Context): Profile {
        val am = context.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo()
        if (am != null) am.getMemoryInfo(memInfo)
        val availMb = (memInfo.availMem / (1024L * 1024L)).toInt().coerceAtLeast(256)
        val totalMb = (memInfo.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(availMb)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val buf = when {
            memInfo.lowMemory || availMb < 768 -> 32 * 1024
            availMb >= 2048 && cores >= 6 -> 128 * 1024
            else -> 64 * 1024
        }
        return Profile(availMb, totalMb, cores, buf)
    }

    fun recommendedSegments(totalBytes: Long, isProActive: Boolean, requestedMax: Int): Int {
        val cap = if (isProActive) requestedMax.coerceIn(1, 16) else requestedMax.coerceIn(1, 8)
        return when {
            totalBytes <= 0L -> 1
            totalBytes < 2L * 1024L * 1024L -> 1
            totalBytes < 10L * 1024L * 1024L -> cap.coerceAtMost(4)
            else -> cap
        }
    }
}

/**
 * Opt-in Wi-Fi + Cellular Network Bonding helper.
 * Acquires a secondary cellular Network handle via ConnectivityManager so secondary HTTP segment workers
 * can stripe traffic over Cellular while primary segments stay on Wi-Fi when explicitly enabled by Pro users.
 */
class NetworkBondingManager(context: Context) {
    private val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    @Volatile
    private var cellularNetwork: Network? = null

    private var activeCallback: ConnectivityManager.NetworkCallback? = null

    fun startBonding() {
        val manager = cm ?: return
        if (activeCallback != null) return
        val req = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                cellularNetwork = network
            }

            override fun onLost(network: Network) {
                if (cellularNetwork == network) {
                    cellularNetwork = null
                }
            }
        }
        runCatching {
            manager.requestNetwork(req, cb)
            activeCallback = cb
        }
    }

    fun secondarySocketFactory(): SocketFactory? = cellularNetwork?.socketFactory

    fun isBondedActive(): Boolean = cellularNetwork != null

    fun stopBonding() {
        val cb = activeCallback ?: return
        activeCallback = null
        cellularNetwork = null
        runCatching { cm?.unregisterNetworkCallback(cb) }
    }
}
