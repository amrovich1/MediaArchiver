package com.mediaarchiver.domain

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import androidx.core.app.NotificationManagerCompat
import com.mediaarchiver.BuildConfig
import com.mediaarchiver.data.db.ArchiveOrganizationDao
import com.mediaarchiver.data.db.DownloadTaskDao
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.engine.Downloader
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.security.AccountStatus
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

enum class DoctorSeverity {
    OK,
    WARNING,
    CRITICAL
}

enum class DoctorFixType {
    NONE,
    CLEAR_CACHE,
    OPEN_NOTIFICATIONS,
    OPEN_BATTERY_SETTINGS,
    OPEN_ACCOUNTS,
    UPDATE_ENGINE,
    WAKE_STUCK_QUEUE
}

data class DoctorCheckItem(
    val id: String,
    val title: String,
    val detail: String,
    val severity: DoctorSeverity,
    val fixType: DoctorFixType = DoctorFixType.NONE
)

data class DoctorReport(
    val checkedAtMs: Long = System.currentTimeMillis(),
    val checks: List<DoctorCheckItem> = emptyList(),
    val freeStorageBytes: Long = 0L,
    val availableRamMb: Long = 0L,
    val totalRamMb: Long = 0L
)

class DownloadDoctorUseCase(
    private val context: Context,
    private val taskDao: DownloadTaskDao,
    private val orgDao: ArchiveOrganizationDao,
    private val settingsStore: SettingsDataStore
) {
    suspend fun runDiagnosis(isArabic: Boolean): DoctorReport = withContext(Dispatchers.IO) {
        val checks = ArrayList<DoctorCheckItem>()
        val prefs = runCatching { settingsStore.preferences.first() }.getOrNull()

        // 1. Storage check
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val statFs = runCatching { StatFs(downloadDir.absolutePath) }.getOrNull()
        val freeBytes = statFs?.availableBytes ?: 0L
        checks += when {
            freeBytes < 250L * 1024L * 1024L -> DoctorCheckItem(
                id = "storage",
                title = if (isArabic) "المساحة التخزينية حرجة" else "Low Storage Space",
                detail = if (isArabic) "المتاح ${formatBytes(freeBytes)} فقط" else "Only ${formatBytes(freeBytes)} available",
                severity = DoctorSeverity.CRITICAL,
                fixType = DoctorFixType.CLEAR_CACHE
            )
            freeBytes < 1024L * 1024L * 1024L -> DoctorCheckItem(
                id = "storage",
                title = if (isArabic) "المساحة التخزينية منخفضة" else "Storage Getting Low",
                detail = formatBytes(freeBytes),
                severity = DoctorSeverity.WARNING,
                fixType = DoctorFixType.CLEAR_CACHE
            )
            else -> DoctorCheckItem(
                id = "storage",
                title = if (isArabic) "المساحة التخزينية ممتازة" else "Storage Healthy",
                detail = if (isArabic) "متاح ${formatBytes(freeBytes)}" else "${formatBytes(freeBytes)} free",
                severity = DoctorSeverity.OK
            )
        }

        // 2. Network check
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val hasNet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        checks += when {
            !hasNet -> DoctorCheckItem(
                id = "network",
                title = if (isArabic) "لا يوجد اتصال بالإنترنت" else "No Internet Connection",
                detail = if (isArabic) "تحقق من الواي فاي أو بيانات الهاتف" else "Check Wi-Fi or mobile data",
                severity = DoctorSeverity.CRITICAL
            )
            prefs?.wifiOnly == true && !isWifi -> DoctorCheckItem(
                id = "network",
                title = if (isArabic) "التحميل مقيد بالواي فاي" else "Wi-Fi Only Mode Active",
                detail = if (isArabic) "الجهاز متصل ببيانات الهاتف الآن" else "Currently on cellular data",
                severity = DoctorSeverity.WARNING
            )
            else -> DoctorCheckItem(
                id = "network",
                title = if (isArabic) "الاتصال بالشبكة مستقر" else "Network Connected",
                detail = if (isWifi) "Wi-Fi" else if (isArabic) "بيانات الهاتف" else "Mobile Data",
                severity = DoctorSeverity.OK
            )
        }

        // 3. Notifications permission
        val notifOk = NotificationManagerCompat.from(context).areNotificationsEnabled()
        checks += if (!notifOk) {
            DoctorCheckItem(
                id = "notifications",
                title = if (isArabic) "الإشعارات معطّلة" else "Notifications Disabled",
                detail = if (isArabic) "مطلوبة لثبات التحميل في الخلفية" else "Recommended for reliable background downloads",
                severity = DoctorSeverity.WARNING,
                fixType = DoctorFixType.OPEN_NOTIFICATIONS
            )
        } else {
            DoctorCheckItem(
                id = "notifications",
                title = if (isArabic) "إشعارات الخلفية مفعّلة" else "Notifications Enabled",
                detail = if (isArabic) "الخدمة جاهزة" else "Background progress active",
                severity = DoctorSeverity.OK
            )
        }

        // 4. Battery Optimization
        val pm = context.getSystemService(PowerManager::class.java)
        val ignoringBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        checks += if (!ignoringBattery) {
            DoctorCheckItem(
                id = "battery",
                title = if (isArabic) "تحسين البطارية مفعّل" else "Battery Optimization Active",
                detail = if (isArabic) "قد يوقف التحميل الطويل عند إغلاق الشاشة" else "May pause long downloads when screen is off",
                severity = DoctorSeverity.WARNING,
                fixType = DoctorFixType.OPEN_BATTERY_SETTINGS
            )
        } else {
            DoctorCheckItem(
                id = "battery",
                title = if (isArabic) "إدارة البطارية مثالية" else "Battery Unconstrained",
                detail = if (isArabic) "مستثنى من التقييد" else "Exempt from aggressive kill",
                severity = DoctorSeverity.OK
            )
        }

        // 5. Engine health
        val failingHosts = runCatching { orgDao.getAllHostReliability() }.getOrDefault(emptyList())
            .count { it.consecutiveFailures >= 2 }
        if (BuildConfig.ENABLE_YTDLP) {
            val engineVer = runCatching { Downloader.getEngineVersion(context) }.getOrNull().orEmpty()
            if (engineVer.isNotBlank() && prefs?.engineVersion != engineVer) {
                runCatching { settingsStore.setEngineVersion(engineVer) }
            }
            checks += when {
                engineVer.isBlank() -> DoctorCheckItem(
                    id = "engine",
                    title = if (isArabic) "محرك yt-dlp يحتاج تهيئة" else "yt-dlp Needs Update",
                    detail = if (isArabic) "حدّث المحرك لتحسين التوافق" else "Update engine for latest extractors",
                    severity = DoctorSeverity.WARNING,
                    fixType = DoctorFixType.UPDATE_ENGINE
                )
                failingHosts > 0 -> DoctorCheckItem(
                    id = "engine",
                    title = if (isArabic) "تحديث المحرك موصى به (v$engineVer)" else "Engine Update Recommended (v$engineVer)",
                    detail = if (isArabic) "$failingHosts مواقع سجّلت أخطاء متكررة • v$engineVer" else "$failingHosts hosts with repeated errors • v$engineVer",
                    severity = DoctorSeverity.WARNING,
                    fixType = DoctorFixType.UPDATE_ENGINE
                )
                else -> DoctorCheckItem(
                    id = "engine",
                    title = if (isArabic) "محرك التحميل سليم (v$engineVer)" else "Download Engine Ready (v$engineVer)",
                    detail = "yt-dlp v$engineVer",
                    severity = DoctorSeverity.OK
                )
            }
        } else {
            checks += if (failingHosts > 0) {
                DoctorCheckItem(
                    id = "engine",
                    title = if (isArabic) "تنبيه موثوقية الخوادم" else "Host Reliability Notice",
                    detail = if (isArabic) "$failingHosts خوادم سجّلت أخطاء اتصال متكررة" else "$failingHosts hosts with repeated connection errors",
                    severity = DoctorSeverity.WARNING
                )
            } else {
                DoctorCheckItem(
                    id = "engine",
                    title = if (isArabic) "محرك التحميل المباشر والبث المفتوح سليم" else "Direct & Open Stream Engine Ready",
                    detail = "HTTP / FTP / Torrent / Open HLS-DASH",
                    severity = DoctorSeverity.OK
                )
            }
        }

        // 6. Account sessions
        val accounts = VeloSecurePrefs.listPlatformAccounts(context)
        val expiredCount = accounts.count { it.status == AccountStatus.EXPIRED }
        if (expiredCount > 0) {
            checks += DoctorCheckItem(
                id = "accounts",
                title = if (isArabic) "جلسات حسابات منتهية ($expiredCount)" else "Expired Sessions ($expiredCount)",
                detail = if (isArabic) "أعد تسجيل الدخول للمنصات المنتهية" else "Re-login expired platform accounts",
                severity = DoctorSeverity.WARNING,
                fixType = DoctorFixType.OPEN_ACCOUNTS
            )
        }

        // 7. Stuck queue tasks
        val queued = taskDao.getAllActiveQueueTasks().count { it.status == TaskStatus.QUEUED }
        val downloading = taskDao.getRunningTasks().size
        if (queued > 0 && downloading == 0 && hasNet) {
            checks += DoctorCheckItem(
                id = "queue",
                title = if (isArabic) "مهام بالانتظار ($queued)" else "Queued Tasks Waiting ($queued)",
                detail = if (isArabic) "يمكنك إيقاظ الطابور الآن" else "Tap to wake queue worker",
                severity = DoctorSeverity.WARNING,
                fixType = DoctorFixType.WAKE_STUCK_QUEUE
            )
        }

        // 8. RAM info
        val am = context.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo()
        if (am != null) am.getMemoryInfo(memInfo)
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)

        DoctorReport(
            checks = checks,
            freeStorageBytes = freeBytes,
            availableRamMb = availRamMb,
            totalRamMb = totalRamMb
        )
    }

    suspend fun buildZeroSecretDiagnosticsReport(): String = withContext(Dispatchers.IO) {
        val prefs = runCatching { settingsStore.preferences.first() }.getOrNull()
        val tasks = runCatching { taskDao.getAllTasks() }.getOrDefault(emptyList())
        val hosts = runCatching { orgDao.getAllHostReliability() }.getOrDefault(emptyList())
        val accounts = VeloSecurePrefs.listPlatformAccounts(context)
        val am = context.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo().also { info -> am?.getMemoryInfo(info) }
        val statFs = runCatching {
            StatFs(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath)
        }.getOrNull()

        buildString {
            appendLine("=== Velo Diagnostics (Zero-Secret) ===")
            appendLine("App: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) [${BuildConfig.FLAVOR}]")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT}, ABI=${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()})")
            appendLine("RAM: avail=${memInfo.availMem / (1024 * 1024)}MB / total=${memInfo.totalMem / (1024 * 1024)}MB | lowMem=${memInfo.lowMemory}")
            appendLine("Storage Free: ${formatBytes(statFs?.availableBytes ?: 0L)}")
            val engineLabel = if (BuildConfig.ENABLE_YTDLP) {
                "yt-dlp=${prefs?.engineVersion?.ifBlank { "unknown" } ?: "unknown"}"
            } else {
                "Play-PureKotlin(Direct+OpenStream+Torrent+FTP)"
            }
            appendLine("Engine: $engineLabel | perfMode=${prefs?.performanceMode}")
            appendLine("Concurrency: max=${prefs?.maxConcurrentDownloads}, frags=${prefs?.concurrentFragments}, segs=${prefs?.directSegments}")
            appendLine("Drive Configured: ${BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()} | Linked: ${!prefs?.driveAccountEmail.isNullOrBlank()}")
            appendLine("Tasks: total=${tasks.size}, queue=${tasks.count { it.status.isActiveQueue }}, completed=${tasks.count { it.status == TaskStatus.COMPLETED && it.deletedAtMs == 0L }}, failed=${tasks.count { it.status == TaskStatus.FAILED }}, trash=${tasks.count { it.deletedAtMs > 0L }}")
            appendLine("Account Domains: ${accounts.filter { it.status != AccountStatus.SIGNED_OUT }.joinToString { "${it.domain}:${it.status.name}" }.ifBlank { "none" }}")
            if (hosts.isNotEmpty()) {
                appendLine("Host Reliability (top 8):")
                hosts.take(8).forEach { h ->
                    appendLine("  - ${h.host}: strategy=${h.winningStrategy.ifBlank { "-" }}, ok=${h.successCount}, fail=${h.failureCount}, consecFail=${h.consecutiveFailures}, avgInspect=${h.lastAvgInspectMs}ms")
                }
            }
            val recentFailures = tasks.filter { it.status == TaskStatus.FAILED }.takeLast(5)
            if (recentFailures.isNotEmpty()) {
                appendLine("Recent Failures (redacted):")
                recentFailures.forEach { t ->
                    val safeErr = VeloUrlSecurity.redactCookiesAndSecrets(
                        VeloUrlSecurity.redactSensitiveUrl(t.errorMessage.take(140))
                    )
                    appendLine("  - [${t.platform}] code=${t.errorCode.ifBlank { "GENERIC" }} msg=$safeErr")
                }
            }
        }
    }
}
