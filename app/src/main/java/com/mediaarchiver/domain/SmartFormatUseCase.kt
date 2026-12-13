package com.mediaarchiver.domain

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import com.mediaarchiver.engine.QualityOption

enum class SmartReason {
    OPTIMAL_WIFI,
    METERED_CELLULAR,
    LOW_STORAGE,
    LOW_BATTERY,
    CHARGING_HIGH_SPEED
}

data class SmartRecommendation(
    val recommendedMaxHeight: Int,
    val reason: SmartReason,
    val freeSpaceMb: Long,
    val isMetered: Boolean,
    val batteryPercent: Int,
    val isCharging: Boolean
)

class SmartFormatUseCase(private val context: Context) {

    fun evaluate(
        availableQualities: List<QualityOption>,
        preferredMaxHeight: Int
    ): SmartRecommendation {
        val freeMb = readFreeStorageMb()
        val isMetered = isMeteredConnection()
        val (batteryPct, isCharging) = readBatteryState()

        val sortedHeights = availableQualities
            .map { it.height }
            .distinct()
            .sorted()

        fun pickClosestAtOrBelow(cap: Int): Int {
            if (sortedHeights.isEmpty()) return cap
            return sortedHeights.lastOrNull { it <= cap } ?: sortedHeights.first()
        }

        val (capHeight, reason) = when {
            freeMb in 1L..512L -> pickClosestAtOrBelow(480) to SmartReason.LOW_STORAGE
            batteryPct in 1..15 && !isCharging -> pickClosestAtOrBelow(480) to SmartReason.LOW_BATTERY
            isMetered -> pickClosestAtOrBelow(minOf(preferredMaxHeight, 720)) to SmartReason.METERED_CELLULAR
            isCharging && !isMetered && freeMb > 2048L ->
                pickClosestAtOrBelow(maxOf(preferredMaxHeight, 1080)) to SmartReason.CHARGING_HIGH_SPEED
            else -> pickClosestAtOrBelow(preferredMaxHeight) to SmartReason.OPTIMAL_WIFI
        }

        return SmartRecommendation(
            recommendedMaxHeight = capHeight,
            reason = reason,
            freeSpaceMb = freeMb,
            isMetered = isMetered,
            batteryPercent = batteryPct,
            isCharging = isCharging
        )
    }

    fun isCurrentlyCharging(): Boolean = readBatteryState().second

    private fun readFreeStorageMb(): Long {
        return runCatching {
            val dir = Environment.getExternalStorageDirectory()
            val stat = StatFs(dir.path)
            stat.availableBytes / (1024L * 1024L)
        }.getOrDefault(4096L)
    }

    private fun isMeteredConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        ) {
            return false
        }
        return cm.isActiveNetworkMetered || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    private fun readBatteryState(): Pair<Int, Boolean> {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return 100 to false

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return pct to charging
    }
}
