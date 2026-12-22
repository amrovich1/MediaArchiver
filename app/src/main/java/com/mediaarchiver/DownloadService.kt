package com.mediaarchiver

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import android.net.Uri
import android.os.Build
import com.mediaarchiver.data.db.ArchiveOrganizationDao
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.DownloadSegmentDao
import com.mediaarchiver.data.db.DownloadTaskDao
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.EngineKind
import com.mediaarchiver.data.db.HostReliabilityEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.db.VeloDatabase
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.data.prefs.DownloadFileCategory
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.data.prefs.UserPreferences
import com.mediaarchiver.domain.ErrorCode
import com.mediaarchiver.domain.ErrorDiagnostics
import com.mediaarchiver.domain.FileIntegrityVerifier
import com.mediaarchiver.engine.ActiveDownloadSession
import com.mediaarchiver.engine.DirectDownloadSession
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.engine.DownloadCancelledException
import com.mediaarchiver.engine.DownloadFailedException
import com.mediaarchiver.engine.DownloadSession
import com.mediaarchiver.engine.DownloadSpec
import com.mediaarchiver.engine.DownloadWaitingNetworkException
import com.mediaarchiver.engine.Downloader
import com.mediaarchiver.engine.FtpDownloadSession
import com.mediaarchiver.engine.GlobalSpeedLimiter
import com.mediaarchiver.engine.ProgressUpdate
import com.mediaarchiver.engine.SftpDownloadSession
import com.mediaarchiver.engine.SmbDownloadSession
import com.mediaarchiver.engine.TorrentDownloadSession
import com.mediaarchiver.engine.TorrentEngine
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.engine.parseExtraClipsSpec
import com.mediaarchiver.security.VeloUrlSecurity
import com.mediaarchiver.worker.QueueScheduleWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class TaskTelemetry(
    val activeConnections: Int = 0,
    val segmentFractions: List<Float> = emptyList()
)

object QueueRuntimeState {
    val waitingForWifi = MutableStateFlow(false)
    val waitingForInternet = MutableStateFlow(false)
    val waitingForCharging = MutableStateFlow(false)
    val activeRunningCount = MutableStateFlow(0)
    val taskTelemetry = MutableStateFlow<Map<Long, TaskTelemetry>>(emptyMap())
    val openFileEvents = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 4)
}

class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var dao: DownloadTaskDao
    private lateinit var segmentDao: DownloadSegmentDao
    private lateinit var orgDao: ArchiveOrganizationDao
    private lateinit var settingsStore: SettingsDataStore

    private val sessions = ConcurrentHashMap<Long, ActiveDownloadSession>()
    private val sessionEngines = ConcurrentHashMap<Long, EngineKind>()
    private val sessionBaseStatus = ConcurrentHashMap<Long, String>()
    private val sessionStartElapsedMs = ConcurrentHashMap<Long, Long>()
    private val timerJobs = ConcurrentHashMap<Long, Job>()

    private val dispatchMutex = Mutex()

    @Volatile
    private var currentPrefs = UserPreferences()

    @Volatile
    private var lastNotifyMs = 0L

    @Volatile
    private var foregroundStarted = false

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiNetworkCallback: ConnectivityManager.NetworkCallback? = null
    private var defaultNetworkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val db = VeloDatabase.getInstance(applicationContext)
        dao = db.downloadTaskDao()
        segmentDao = db.downloadSegmentDao()
        orgDao = db.archiveOrganizationDao()
        settingsStore = SettingsDataStore(applicationContext)
        createChannels()
        registerConnectivityMonitors()

        scope.launch {
            dao.recoverInterruptedDownloads()
            settingsStore.preferences.collect { prefs ->
                currentPrefs = prefs
                GlobalSpeedLimiter.setGlobalLimitKbps(prefs.globalSpeedLimitKbps)
                dispatchNextTasks()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground()
        when (intent?.action) {
            ACTION_WAKE_QUEUE -> scope.launch { dispatchNextTasks() }
            ACTION_PAUSE_TASK -> {
                val id = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                if (id > 0) scope.launch { handlePauseTask(id) }
            }
            ACTION_RESUME_TASK -> {
                val id = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                if (id > 0) scope.launch { handleResumeTask(id) }
            }
            ACTION_CANCEL_TASK -> {
                val id = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                if (id > 0) scope.launch { handleCancelTask(id) }
            }
            ACTION_REFRESH_LINK -> {
                val id = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                if (id > 0) scope.launch { handleRefreshLink(id) }
            }
            ACTION_PAUSE_ALL -> scope.launch { handlePauseAll() }
            ACTION_RESUME_ALL -> scope.launch { handleResumeAll() }
            ACTION_CANCEL_ALL -> scope.launch { handleCancelAll() }
            else -> scope.launch { dispatchNextTasks() }
        }
        return START_NOT_STICKY
    }

    private fun ensureForeground() {
        if (foregroundStarted) return
        foregroundStarted = true
        ServiceCompat.startForeground(
            this,
            NOTIF_ID,
            buildNotification(null),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    private fun computeYtdlpMaxPool(userMax: Int): Int {
        val am = getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        val availMb = if (am != null) {
            am.getMemoryInfo(info)
            (info.availMem / (1024L * 1024L)).toInt()
        } else 1024
        val memCap = when {
            info.lowMemory || availMb < 650 -> 1
            availMb < 1100 -> 2
            else -> (availMb / 300).coerceAtLeast(1)
        }
        val pm = getSystemService(PowerManager::class.java)
        val thermalCap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            when {
                pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> 1
                pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE -> 2
                else -> 6
            }
        } else 6
        val perfCap = if (currentPrefs.performanceMode) 1 else 6
        return minOf(userMax.coerceIn(1, 20), memCap, thermalCap, perfCap, 6)
    }

    private fun computeDirectMaxPool(userMax: Int): Int {
        val pm = getSystemService(PowerManager::class.java)
        val thermalCap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            when {
                pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> 1
                pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE -> 2
                else -> 20
            }
        } else 20
        val perfCap = if (currentPrefs.performanceMode) 2 else 20
        return minOf(userMax.coerceIn(1, 20), thermalCap, perfCap)
    }

    private suspend fun dispatchNextTasks() {
        dispatchMutex.withLock {
            currentPrefs = settingsStore.preferences.first()

            if (!isNetworkAvailable()) {
                QueueRuntimeState.waitingForInternet.value = true
                QueueRuntimeState.waitingForWifi.value = false
                val runningIds = sessions.keys.toList()
                for (id in runningIds) {
                    sessions[id]?.pause(waitingForNetwork = true)
                    dao.updateStatus(id, TaskStatus.QUEUED, getString(R.string.queue_network_waiting))
                }
                val queuedTasks = dao.getNextQueued(30)
                for (q in queuedTasks) {
                    if (q.statusMessage != getString(R.string.queue_network_waiting)) {
                        dao.updateStatus(q.id, TaskStatus.QUEUED, getString(R.string.queue_network_waiting))
                    }
                }
                updateActiveStateAndNotification()
                return
            } else {
                QueueRuntimeState.waitingForInternet.value = false
            }

            if (currentPrefs.wifiOnly && !isOnWifi()) {
                QueueRuntimeState.waitingForWifi.value = true
                val runningIds = sessions.keys.toList()
                for (id in runningIds) {
                    sessions[id]?.pause(waitingForNetwork = true)
                    dao.updateStatus(id, TaskStatus.PAUSED, getString(R.string.queue_wifi_waiting))
                }
                updateActiveStateAndNotification()
                return
            } else {
                QueueRuntimeState.waitingForWifi.value = false
            }

            val overMobileQuota = !isOnWifi() &&
                currentPrefs.mobileDataQuotaMb > 0L &&
                currentPrefs.mobileDataUsedBytes >= currentPrefs.mobileDataQuotaMb * 1024L * 1024L
            if (overMobileQuota) {
                val runningIds = sessions.keys.toList()
                for (id in runningIds) {
                    sessions[id]?.pause(waitingForNetwork = true)
                    dao.updateStatus(id, TaskStatus.PAUSED, getString(R.string.queue_mobile_quota_reached))
                }
                updateActiveStateAndNotification()
                return
            }

            val now = System.currentTimeMillis()
            val chargingNow = isCharging()

            val userMax = currentPrefs.maxConcurrentDownloads.coerceIn(1, 20)
            val ytPoolCap = computeYtdlpMaxPool(userMax)
            val directPoolCap = computeDirectMaxPool(userMax)
            val torrentPoolCap = if (currentPrefs.performanceMode) 1 else currentPrefs.torrentMaxActive.coerceIn(1, 3)

            var ytRunning = sessions.entries.count { (id, sess) ->
                !sess.isPaused() && sessionEngines[id] == EngineKind.YTDLP
            }
            var directRunning = sessions.entries.count { (id, sess) ->
                !sess.isPaused() && (sessionEngines[id] == EngineKind.DIRECT || sessionEngines[id] == EngineKind.FTP)
            }
            var torrentRunning = sessions.entries.count { (id, sess) ->
                !sess.isPaused() && sessionEngines[id] == EngineKind.TORRENT
            }

            val candidates = dao.getNextQueued(30)
            var launched = 0
            var earliestFutureMs = Long.MAX_VALUE
            var waitingChargingAny = false

            val automationRules = com.mediaarchiver.security.VeloSecurePrefs.loadAutomationRules(this)
            for (task in candidates) {
                val autoMatch = com.mediaarchiver.domain.AutomationRecipesEngine.evaluate(
                    task.pageSourceUrl.ifBlank { task.url },
                    automationRules,
                    task.isAudioOnly
                )
                val needsCharging = task.requireCharging || currentPrefs.scheduleChargingOnly
                when {
                    task.scheduledAtMs > now -> {
                        if (task.scheduledAtMs < earliestFutureMs) {
                            earliestFutureMs = task.scheduledAtMs
                        }
                        if (task.statusMessage.isBlank()) {
                            dao.updateStatus(task.id, TaskStatus.QUEUED, getString(R.string.queue_scheduled_waiting))
                        }
                    }
                    needsCharging && !chargingNow -> {
                        waitingChargingAny = true
                        dao.updateStatus(task.id, TaskStatus.QUEUED, getString(R.string.queue_charging_waiting))
                    }
                    autoMatch?.forceWifiOnly == true && !isOnWifi() -> {
                        dao.updateStatus(task.id, TaskStatus.PAUSED, getString(R.string.queue_wifi_waiting))
                    }
                    task.engineKind == EngineKind.TORRENT && currentPrefs.torrentWifiOnly && !isOnWifi() -> {
                        dao.updateStatus(task.id, TaskStatus.PAUSED, getString(R.string.queue_wifi_waiting))
                    }
                    task.engineKind == EngineKind.TORRENT && torrentRunning < torrentPoolCap -> {
                        launchTaskSession(task)
                        torrentRunning++
                        launched++
                    }
                    (task.engineKind == EngineKind.DIRECT || task.engineKind == EngineKind.FTP) && directRunning < directPoolCap -> {
                        launchTaskSession(task)
                        directRunning++
                        launched++
                    }
                    task.engineKind == EngineKind.YTDLP && ytRunning < ytPoolCap -> {
                        launchTaskSession(task)
                        ytRunning++
                        launched++
                    }
                }
            }

            QueueRuntimeState.waitingForCharging.value = waitingChargingAny
            if (earliestFutureMs < Long.MAX_VALUE || waitingChargingAny) {
                val delayMs = if (earliestFutureMs < Long.MAX_VALUE) {
                    (earliestFutureMs - now).coerceAtLeast(5_000L)
                } else {
                    0L
                }
                QueueScheduleWorker.scheduleWakeUp(
                    context = applicationContext,
                    delayMs = delayMs,
                    requireCharging = waitingChargingAny && earliestFutureMs == Long.MAX_VALUE,
                    wifiOnly = currentPrefs.wifiOnly
                )
            }

            updateActiveStateAndNotification()

            if (sessions.isEmpty() && launched == 0) {
                stopForegroundAndSelf(forceAllowWhenDeferred = true)
            }
        }
    }

    private suspend fun launchTaskSession(task: DownloadTaskEntity) {
        if (sessions.containsKey(task.id)) return

        val audioFmt = AudioFormat.entries.firstOrNull {
            it.ext.equals(task.targetFormat, ignoreCase = true)
        } ?: AudioFormat.M4A

        val videoContainer = VideoContainer.entries.firstOrNull {
            it.ext.equals(task.targetFormat, ignoreCase = true)
        } ?: currentPrefs.defaultVideoContainer

        val category = runCatching {
            DownloadFileCategory.valueOf(task.profileCategory)
        }.getOrElse {
            DownloadFileCategory.classify(
                url = task.url,
                mimeType = task.mimeType,
                fileName = task.title,
                engineKind = task.engineKind
            )
        }
        val profile = currentPrefs.profileFor(category)

        val effectiveTemplate = task.filenameTemplate
            .ifBlank { profile.filenameTemplate }
            .ifBlank { currentPrefs.filenameTemplate }

        val effectiveSpeedLimit = when {
            task.speedLimitKbps > 0 -> task.speedLimitKbps
            profile.speedLimitKbps > 0 -> profile.speedLimitKbps
            else -> currentPrefs.globalSpeedLimitKbps
        }

        val parsedHeaders = parseHeadersJson(task.customHeadersJson)
        val parsedMirrors = parseMirrorsJson(task.mirrorsJson)
        val parsedTorrentIndices = task.torrentSelectedIndices
            .split(',')
            .mapNotNull { it.trim().toIntOrNull() }

        val headerUserAgent = parsedHeaders.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value
            ?.trim()
            .orEmpty()

        val spec = DownloadSpec(
            taskId = task.id,
            url = task.url,
            audioOnly = task.isAudioOnly,
            audioFormat = audioFmt,
            maxHeight = task.maxHeight,
            subtitleLang = task.subtitleLang,
            clipStart = task.clipStartSec,
            clipEnd = task.clipEndSec,
            estimatedBytes = task.estimatedBytes,
            hasPreferred = task.hasPreferred,
            preferredClient = task.preferredClient,
            preferredCookies = task.preferredCookies,
            title = task.title,
            channelName = task.channelName,
            platform = task.platform,
            videoContainer = videoContainer,
            audioBitrateKbps = task.audioBitrateKbps,
            embedArtwork = task.embedArtwork,
            extraClips = parseExtraClipsSpec(task.extraClipsSpec),
            filenameTemplate = effectiveTemplate,
            autoSubfolder = currentPrefs.autoSubfolderByPlatform,
            speedLimitKbps = effectiveSpeedLimit,
            skipCookies = task.skipCookies,
            concurrentFragments = currentPrefs.concurrentFragments,
            engineKind = task.engineKind,
            refererUrl = task.refererUrl,
            mimeType = task.mimeType,
            etag = task.etag,
            lastModified = task.lastModified,
            supportsRange = task.supportsRange,
            directSegments = profile.segments.coerceIn(1, 16),
            profileCategory = category,
            profileSubfolder = com.mediaarchiver.domain.AutomationRecipesEngine.evaluate(
                task.pageSourceUrl.ifBlank { task.url },
                com.mediaarchiver.security.VeloSecurePrefs.loadAutomationRules(this),
                    task.isAudioOnly
            )?.targetSubfolder?.takeIf { it.isNotBlank() } ?: profile.subfolder,
            existsPolicy = profile.existsPolicy,
            openAfterDownload = profile.openAfterDownload,
            customHeaders = parsedHeaders,
            basicAuthHeader = task.basicAuthHeader,
            mirrors = parsedMirrors,
            expectedChecksum = task.expectedChecksum,
            checksumAlgorithm = task.checksumAlgorithm,
            useAccountDomain = task.useAccountDomain,
            pageSourceUrl = task.pageSourceUrl,
            maxConnectionsPerHost = currentPrefs.maxConnectionsPerHost,
            connectTimeoutSec = currentPrefs.connectTimeoutSec,
            readTimeoutSec = currentPrefs.readTimeoutSec,
            maxRetries = currentPrefs.maxRetries,
            maxRedirects = currentPrefs.maxRedirects,
            customUserAgent = headerUserAgent.ifBlank { currentPrefs.effectiveUserAgent() },
            torrentSelectedIndices = parsedTorrentIndices,
            torrentSequential = task.torrentSequential,
            torrentSeedAfterFinish = currentPrefs.torrentSeedAfterFinish,
            torrentWifiOnly = currentPrefs.torrentWifiOnly,
            infoJsonPath = task.infoJsonPath
        )

        val initialStatus = "جاري تحليل الرابط…"
        sessionBaseStatus[task.id] = initialStatus
        sessionStartElapsedMs[task.id] = SystemClock.elapsedRealtime()
        dao.updateStatus(task.id, TaskStatus.DOWNLOADING, formatStatusWithElapsed(task.id, initialStatus))
        acquireWakeLock()

        val listener = object : DownloadSession.Listener {
            @Volatile
            private var lastDbProgressMs = 0L

            @Volatile
            private var lastDbFraction = -1f

            override fun onStatus(text: String) {
                sessionBaseStatus[task.id] = text
                scope.launch {
                    val current = dao.getById(task.id)
                    if (current?.status == TaskStatus.DOWNLOADING) {
                        val combined = formatStatusWithElapsed(task.id, text)
                        dao.updateStatus(task.id, TaskStatus.DOWNLOADING, combined)
                        throttledNotify(current.copy(statusMessage = combined))
                    }
                }
            }

            override fun onProgress(update: ProgressUpdate) {
                if (update.segmentFractions.isNotEmpty() || update.activeConnections > 0) {
                    QueueRuntimeState.taskTelemetry.update { current ->
                        current + (task.id to TaskTelemetry(
                            activeConnections = update.activeConnections,
                            segmentFractions = update.segmentFractions
                        ))
                    }
                }
                val now = SystemClock.elapsedRealtime()
                val delta = kotlin.math.abs(update.fraction - lastDbFraction)
                val shouldPersist = update.fraction >= 0.995f ||
                    lastDbProgressMs == 0L ||
                    (now - lastDbProgressMs >= 180L && delta >= 0.004f)
                if (!shouldPersist) return
                lastDbProgressMs = now
                lastDbFraction = update.fraction

                scope.launch {
                    dao.updateProgress(
                        id = task.id,
                        progress = update.fraction,
                        downloaded = update.downloadedBytes,
                        total = update.totalBytes,
                        speed = update.speedText,
                        eta = update.etaText
                    )
                    if (now - lastNotifyMs >= 900L) {
                        lastNotifyMs = now
                        val current = dao.getById(task.id)
                        refreshNotification(current)
                    }
                }
            }
        }

        val lowerUrl = spec.url.trim().lowercase(Locale.US)
        val session: ActiveDownloadSession = when {
            lowerUrl.startsWith("sftp://") -> SftpDownloadSession(
                ctx = applicationContext,
                spec = spec,
                isNetworkAvailable = { isNetworkAvailable() && (!currentPrefs.wifiOnly || isOnWifi()) },
                listener = listener
            )
            lowerUrl.startsWith("smb://") -> SmbDownloadSession(
                ctx = applicationContext,
                spec = spec,
                isNetworkAvailable = { isNetworkAvailable() && (!currentPrefs.wifiOnly || isOnWifi()) },
                listener = listener
            )
            spec.engineKind == EngineKind.DIRECT -> DirectDownloadSession(
                ctx = applicationContext,
                spec = spec,
                segmentDao = segmentDao,
                taskDao = dao,
                isNetworkAvailable = { isNetworkAvailable() && (!currentPrefs.wifiOnly || isOnWifi()) },
                listener = listener
            )
            spec.engineKind == EngineKind.FTP -> FtpDownloadSession(
                ctx = applicationContext,
                spec = spec,
                isNetworkAvailable = { isNetworkAvailable() && (!currentPrefs.wifiOnly || isOnWifi()) },
                listener = listener
            )
            spec.engineKind == EngineKind.TORRENT -> TorrentDownloadSession(
                ctx = applicationContext,
                spec = spec,
                isNetworkAvailable = { isNetworkAvailable() },
                isWifiConnected = { isOnWifi() },
                maxActiveTorrents = currentPrefs.torrentMaxActive,
                listener = listener
            )
            else -> DownloadSession(
                ctx = applicationContext,
                spec = spec,
                listener = listener,
                isNetworkAvailable = { isNetworkAvailable() && (!currentPrefs.wifiOnly || isOnWifi()) }
            )
        }

        sessions[task.id] = session
        sessionEngines[task.id] = spec.engineKind
        QueueRuntimeState.activeRunningCount.value = sessions.size

        startElapsedTimer(task.id)

        scope.launch {
            runSession(task, spec, session)
        }
    }

    private fun parseHeadersJson(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k)
                if (k.isNotBlank() && v.isNotBlank()) map[k] = v
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun parseMirrorsJson(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    private fun startElapsedTimer(taskId: Long) {
        timerJobs[taskId]?.cancel()
        timerJobs[taskId] = scope.launch {
            while (isActive) {
                delay(1000L)
                val sess = sessions[taskId] ?: break
                if (sess.isPaused()) continue
                val base = sessionBaseStatus[taskId] ?: "جاري التحميل…"
                val current = dao.getById(taskId)
                if (current?.status == TaskStatus.DOWNLOADING) {
                    val combined = formatStatusWithElapsed(taskId, base)
                    dao.updateStatus(taskId, TaskStatus.DOWNLOADING, combined)
                }
            }
        }
    }

    private fun formatStatusWithElapsed(taskId: Long, baseStatus: String): String {
        val started = sessionStartElapsedMs[taskId] ?: return baseStatus
        val sec = ((SystemClock.elapsedRealtime() - started) / 1000L).coerceAtLeast(0L)
        val m = sec / 60L
        val s = sec % 60L
        val timer = String.format(Locale.US, "%02d:%02d", m, s)
        return "$baseStatus • $timer"
    }

    private suspend fun runSession(
        task: DownloadTaskEntity,
        spec: DownloadSpec,
        session: ActiveDownloadSession
    ) {
        var successMessage: String? = null
        var cancelled = false
        var waitingNetwork = false
        var errorText: String? = null
        var scheduledAutoRetry = false

        try {
            val saved = session.run()
            if (!isOnWifi() && saved.fileSizeBytes > 0L) {
                runCatching { settingsStore.addMobileDataUsage(saved.fileSizeBytes) }
            }
            val isAv = task.engineKind == EngineKind.YTDLP ||
                spec.mimeType.startsWith("video/", ignoreCase = true) ||
                spec.mimeType.startsWith("audio/", ignoreCase = true)
            val integrity = FileIntegrityVerifier.verifyAndHash(
                context = applicationContext,
                contentUri = saved.contentUri,
                expectedExtOrMime = spec.mimeType.ifBlank { saved.displayPath },
                isAudioOrVideo = isAv
            )
            if (!integrity.isValid) {
                if (saved.contentUri.isNotBlank()) {
                    runCatching { contentResolver.delete(Uri.parse(saved.contentUri), null, null) }
                }
                throw DownloadFailedException(integrity.reason.ifBlank { "Downloaded file failed integrity check" })
            }
            dao.markCompleted(
                id = task.id,
                outputUri = saved.contentUri,
                displayPath = saved.displayPath,
                fileSize = saved.fileSizeBytes,
                completedAt = System.currentTimeMillis(),
                message = saved.displayPath
            )
            if (integrity.sha256Hex.isNotBlank()) {
                dao.updateFileHash(task.id, integrity.sha256Hex)
            }
            if (saved.checksumStatus.isNotBlank()) {
                dao.updateChecksumStatus(task.id, saved.checksumStatus)
            }
            recordHostSuccess(task.url)
            val webDavCfg = com.mediaarchiver.security.VeloSecurePrefs.loadWebDavConfig(applicationContext)
            if (webDavCfg.enabled && webDavCfg.serverBaseUrl.isNotBlank()) {
                com.mediaarchiver.domain.WebDavSyncWorker.triggerImmediateSync(
                    context = applicationContext,
                    wifiOnly = webDavCfg.wifiOnly
                )
            }
            if (spec.openAfterDownload &&
                saved.contentUri.isNotBlank() &&
                !VeloUrlSecurity.isExecutableOrPackage(saved.displayPath, spec.mimeType)
            ) {
                QueueRuntimeState.openFileEvents.tryEmit(
                    saved.contentUri to spec.mimeType.ifBlank { "*/*" }
                )
            }
            successMessage = "${task.title}\n${saved.displayPath}"
        } catch (_: DownloadCancelledException) {
            cancelled = true
            dao.deleteById(task.id)
        } catch (_: DownloadWaitingNetworkException) {
            waitingNetwork = true
            val currentInDb = dao.getById(task.id)
            if (currentInDb != null && currentInDb.status != TaskStatus.PAUSED) {
                val msg = if ((currentPrefs.wifiOnly || spec.engineKind == EngineKind.TORRENT && spec.torrentWifiOnly) &&
                    !isOnWifi() && isNetworkAvailable()
                ) {
                    getString(R.string.queue_wifi_waiting)
                } else {
                    getString(R.string.queue_network_waiting)
                }
                val nextStatus = if ((currentPrefs.wifiOnly || spec.engineKind == EngineKind.TORRENT && spec.torrentWifiOnly) &&
                    !isOnWifi() && isNetworkAvailable()
                ) {
                    TaskStatus.PAUSED
                } else {
                    TaskStatus.QUEUED
                }
                dao.updateStatus(task.id, nextStatus, msg)
            }
        } catch (t: Throwable) {
            if (!isNetworkAvailable()) {
                waitingNetwork = true
                dao.updateStatus(task.id, TaskStatus.QUEUED, getString(R.string.queue_network_waiting))
            } else {
                val reason = shortReason(t)
                if (t is DownloadFailedException && t.traceReport.isNotBlank()) {
                    dao.updateTrace(task.id, t.traceReport)
                }
                val diagnosis = ErrorDiagnostics.diagnoseDetailed(reason)
                val latest = dao.getById(task.id) ?: task
                val consecutiveHostFailures = recordHostFailure(task.url)

                // Auto-refresh expired CDN/direct URL once while keeping task fresh
                if (diagnosis.errorCode == ErrorCode.EXPIRED_URL && latest.retryCount < 1) {
                    val pageUrl = latest.pageSourceUrl.ifBlank { latest.refererUrl }.ifBlank { latest.url }
                    val refreshed = DirectDownloader.refreshExpiredLinkDetailed(
                        ctx = applicationContext,
                        pageUrl = pageUrl,
                        originalTitle = latest.title,
                        preferredHeight = latest.maxHeight
                    )
                    if (refreshed != null) {
                        scheduledAutoRetry = true
                        dao.incrementRetryCount(task.id)
                        dao.updateRefreshedTask(
                            id = task.id,
                            newUrl = refreshed.url,
                            engineKind = refreshed.engineKind,
                            refererUrl = refreshed.refererUrl.ifBlank { pageUrl },
                            customHeadersJson = refreshed.headersJson.ifBlank { latest.customHeadersJson },
                            mimeType = refreshed.mimeType.ifBlank { latest.mimeType },
                            targetFormat = refreshed.targetFormat.ifBlank { latest.targetFormat },
                            pageSourceUrl = pageUrl,
                            trace = refreshed.traceReport.ifBlank { latest.resolutionTrace }
                        )
                        delay(1_200L)
                    }
                }

                // Auto-update yt-dlp (Nightly channel) after 2 repeated host failures (6h cooldown)
                if (!scheduledAutoRetry &&
                    BuildConfig.ENABLE_YTDLP &&
                    spec.engineKind == EngineKind.YTDLP &&
                    consecutiveHostFailures >= 2 &&
                    latest.retryCount < 2 &&
                    shouldTryAutoEngineUpdate(task.url)
                ) {
                    val updated = runCatching {
                        Downloader.updateEngine(applicationContext)
                        true
                    }.getOrDefault(false)
                    if (updated) {
                        scheduledAutoRetry = true
                        dao.incrementRetryCount(task.id)
                        dao.updateStatus(
                            task.id,
                            TaskStatus.QUEUED,
                            getString(R.string.queue_retrying_fmt, latest.retryCount + 1, 3)
                        )
                        delay(1_500L)
                    }
                }

                if (!scheduledAutoRetry && diagnosis.isTransient && latest.retryCount < 3) {
                    val attemptNum = latest.retryCount + 1
                    scheduledAutoRetry = true
                    dao.incrementRetryCount(task.id)
                    dao.updateStatus(
                        task.id,
                        TaskStatus.QUEUED,
                        getString(R.string.queue_retrying_fmt, attemptNum, 3)
                    )
                    delay(minOf(15_000L, 2_500L * attemptNum))
                } else if (!scheduledAutoRetry) {
                    errorText = reason
                    dao.markFailedWithCode(
                        id = task.id,
                        errorCode = diagnosis.errorCode.name,
                        error = errorText,
                        message = errorText,
                        failedAt = System.currentTimeMillis()
                    )
                }
            }
        } finally {
            timerJobs.remove(task.id)?.cancel()
            sessions.remove(task.id)
            sessionEngines.remove(task.id)
            sessionBaseStatus.remove(task.id)
            sessionStartElapsedMs.remove(task.id)
            QueueRuntimeState.taskTelemetry.update { it - task.id }
            QueueRuntimeState.activeRunningCount.value = sessions.size
        }

        if (!scheduledAutoRetry && !waitingNetwork) {
            withContext(Dispatchers.Main) {
                if (successMessage != null) {
                    showResultNotification(ok = true, text = successMessage, taskId = task.id.toInt())
                } else if (!cancelled && errorText != null) {
                    showResultNotification(
                        ok = false,
                        text = "${task.title}\n$errorText",
                        taskId = task.id.toInt()
                    )
                }
            }
        }

        dispatchNextTasks()
    }

    private suspend fun handlePauseTask(taskId: Long) {
        val active = sessions[taskId]
        if (active != null) {
            active.pause(waitingForNetwork = false)
        }
        dao.updateStatus(taskId, TaskStatus.PAUSED, getString(R.string.phase_paused))
        updateActiveStateAndNotification()
        dispatchNextTasks()
    }

    private suspend fun handleResumeTask(taskId: Long) {
        val active = sessions[taskId]
        if (active != null) {
            dao.updateStatus(taskId, TaskStatus.DOWNLOADING, getString(R.string.phase_downloading))
            active.resume()
        } else {
            dao.updateStatus(taskId, TaskStatus.QUEUED, getString(R.string.phase_queued))
            dispatchNextTasks()
        }
        updateActiveStateAndNotification()
    }

    private suspend fun handleCancelTask(taskId: Long) {
        val active = sessions[taskId]
        if (active != null) {
            active.cancel()
        } else {
            Downloader.taskDir(applicationContext, taskId).deleteRecursively()
            dao.deleteById(taskId)
        }
        updateActiveStateAndNotification()
        dispatchNextTasks()
    }

    private suspend fun handleRefreshLink(taskId: Long) {
        val task = dao.getById(taskId) ?: return
        val candidates = listOf(task.pageSourceUrl, task.refererUrl, task.url)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (candidates.isEmpty()) {
            dao.markFailed(taskId, "لا يوجد رابط أصلي لإعادة التحديث", "تعذر تحديث الرابط", System.currentTimeMillis())
            return
        }
        dao.updateStatus(taskId, TaskStatus.QUEUED, "جاري تحديث الرابط…")
        candidates.forEach { com.mediaarchiver.engine.LinkRouter.invalidateCacheForUrl(it) }

        var matchedSource = candidates.first()
        var refreshed: DirectDownloader.RefreshedLinkResult? = null
        for (candidate in candidates) {
            val res = runCatching {
                DirectDownloader.refreshExpiredLinkDetailed(
                    ctx = applicationContext,
                    pageUrl = candidate,
                    originalTitle = task.title,
                    preferredHeight = task.maxHeight
                )
            }.getOrNull()
            if (res != null) {
                matchedSource = candidate
                refreshed = res
                break
            }
        }
        if (refreshed != null) {
            runCatching { Downloader.taskDir(applicationContext, taskId).deleteRecursively() }
            dao.resetRetryCount(taskId)
            dao.updateRefreshedTask(
                id = taskId,
                newUrl = refreshed.url,
                engineKind = refreshed.engineKind,
                refererUrl = refreshed.refererUrl.ifBlank { matchedSource },
                customHeadersJson = refreshed.headersJson.ifBlank { task.customHeadersJson },
                mimeType = refreshed.mimeType.ifBlank { task.mimeType },
                targetFormat = refreshed.targetFormat.ifBlank { task.targetFormat },
                pageSourceUrl = matchedSource,
                trace = refreshed.traceReport
            )
            dispatchNextTasks()
        } else {
            dao.markFailed(taskId, "تعذر تحديث الرابط تلقائياً من الصفحة الأصلية", "تعذر تحديث الرابط", System.currentTimeMillis())
        }
    }

    private suspend fun handlePauseAll() {
        sessions.values.forEach { it.pause(waitingForNetwork = false) }
        dao.getRunningTasks().forEach {
            dao.updateStatus(it.id, TaskStatus.PAUSED, getString(R.string.phase_paused))
        }
        updateActiveStateAndNotification()
    }

    private suspend fun handleResumeAll() {
        dao.getPausedTasks().forEach { task ->
            val active = sessions[task.id]
            if (active != null) {
                dao.updateStatus(task.id, TaskStatus.DOWNLOADING, getString(R.string.phase_downloading))
                active.resume()
            } else {
                dao.updateStatus(task.id, TaskStatus.QUEUED, getString(R.string.phase_queued))
            }
        }
        dispatchNextTasks()
    }

    private suspend fun handleCancelAll() {
        val activeQueue = dao.getAllActiveQueueTasks()
        sessions.values.forEach { it.cancel() }
        sessions.clear()
        sessionEngines.clear()
        timerJobs.values.forEach { it.cancel() }
        timerJobs.clear()
        for (task in activeQueue) {
            Downloader.taskDir(applicationContext, task.id).deleteRecursively()
        }
        dao.deleteAllActiveQueue()
        QueueRuntimeState.waitingForWifi.value = false
        QueueRuntimeState.waitingForInternet.value = false
        QueueRuntimeState.activeRunningCount.value = 0
        releaseWakeLock()
        stopForegroundAndSelf()
    }

    private suspend fun updateActiveStateAndNotification() {
        val running = dao.getRunningTasks()
        QueueRuntimeState.activeRunningCount.value = running.size
        if (running.isEmpty()) {
            releaseWakeLock()
        }
        refreshNotification(running.firstOrNull())
    }

    private fun throttledNotify(task: DownloadTaskEntity?) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastNotifyMs >= 600L) {
            lastNotifyMs = now
            refreshNotification(task)
        }
    }

    private suspend fun stopForegroundAndSelf(forceAllowWhenDeferred: Boolean = false) {
        val running = dao.getRunningTasks()
        val hasImmediateQueued = !forceAllowWhenDeferred && dao.getNextQueued(1).isNotEmpty()
        if (running.isEmpty() && !hasImmediateQueued && sessions.isEmpty() && !QueueRuntimeState.waitingForInternet.value) {
            releaseWakeLock()
            withContext(Dispatchers.Main) {
                foregroundStarted = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun shortReason(t: Throwable): String {
        val text = t.message ?: t.javaClass.simpleName
        if (t is DownloadFailedException) return text.take(800)
        return (text.lines().lastOrNull { it.isNotBlank() } ?: "Unknown error").take(300)
    }

    private fun extractHostForReliability(url: String): String {
        return runCatching {
            Uri.parse(url).host?.lowercase(Locale.US)?.removePrefix("www.")?.removePrefix("m.").orEmpty()
        }.getOrDefault("")
    }

    private suspend fun recordHostSuccess(url: String) {
        val host = extractHostForReliability(url)
        if (host.isBlank()) return
        runCatching {
            val prev = orgDao.getHostReliability(host) ?: HostReliabilityEntity(host = host)
            orgDao.upsertHostReliability(
                prev.copy(
                    successCount = prev.successCount + 1,
                    consecutiveFailures = 0,
                    lastSuccessAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun recordHostFailure(url: String): Int {
        val host = extractHostForReliability(url)
        if (host.isBlank()) return 1
        return runCatching {
            val prev = orgDao.getHostReliability(host) ?: HostReliabilityEntity(host = host)
            val nextConsec = prev.consecutiveFailures + 1
            orgDao.upsertHostReliability(
                prev.copy(
                    failureCount = prev.failureCount + 1,
                    consecutiveFailures = nextConsec,
                    lastFailureAtMs = System.currentTimeMillis()
                )
            )
            nextConsec
        }.getOrDefault(1)
    }

    private suspend fun shouldTryAutoEngineUpdate(url: String): Boolean {
        val host = extractHostForReliability(url)
        if (host.isBlank()) return false
        return runCatching {
            val prev = orgDao.getHostReliability(host) ?: HostReliabilityEntity(host = host)
            val now = System.currentTimeMillis()
            if (now - prev.lastAutoUpdateAttemptMs < 6L * 3600_000L) {
                false
            } else {
                orgDao.upsertHostReliability(prev.copy(lastAutoUpdateAttemptMs = now))
                true
            }
        }.getOrDefault(false)
    }

    // ---------- Connectivity & Power ----------

    private fun isCharging(): Boolean {
        val intent = runCatching {
            registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return false
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isOnWifi(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun registerConnectivityMonitors() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return

        val defaultCb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    QueueRuntimeState.waitingForInternet.value = false
                    dispatchNextTasks()
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val hasNet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                if (hasNet) {
                    scope.launch {
                        QueueRuntimeState.waitingForInternet.value = false
                        dispatchNextTasks()
                    }
                }
            }

            override fun onLost(network: Network) {
                scope.launch {
                    delay(400L)
                    if (!isNetworkAvailable() || (currentPrefs.wifiOnly && !isOnWifi())) {
                        dispatchNextTasks()
                    }
                }
            }
        }
        defaultNetworkCallback = defaultCb
        runCatching { cm.registerDefaultNetworkCallback(defaultCb) }

        val wifiReq = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        val wifiCb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (currentPrefs.wifiOnly) {
                    scope.launch { handleResumeAll() }
                }
            }

            override fun onLost(network: Network) {
                if (currentPrefs.wifiOnly) {
                    scope.launch { dispatchNextTasks() }
                }
            }
        }
        wifiNetworkCallback = wifiCb
        runCatching { cm.registerNetworkCallback(wifiReq, wifiCb) }
    }

    // ---------- Notifications ----------

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_PROGRESS,
                getString(R.string.notif_channel_progress),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_RESULT,
                getString(R.string.notif_channel_result),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
    }

    private fun refreshNotification(task: DownloadTaskEntity?) {
        if (!foregroundStarted) return
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID, buildNotification(task))
    }

    private fun buildNotification(task: DownloadTaskEntity?): Notification {
        val waitingWifi = QueueRuntimeState.waitingForWifi.value
        val waitingNet = QueueRuntimeState.waitingForInternet.value
        val activeCount = sessions.size

        val percent = ((task?.progress ?: 0f) * 100f).toInt().coerceIn(0, 100)
        val title = if (task != null) {
            if (activeCount > 1) "${getString(R.string.app_name)} ($activeCount)" else task.title.take(40)
        } else {
            getString(R.string.app_name)
        }

        val body = when {
            waitingNet -> getString(R.string.queue_network_waiting)
            waitingWifi -> getString(R.string.queue_wifi_waiting)
            task == null -> getString(R.string.notif_preparing)
            task.status == TaskStatus.PAUSED -> getString(R.string.notif_paused, percent)
            percent > 0 -> {
                val bytesInfo = if (task.totalBytes > 0) {
                    "${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}"
                } else {
                    task.statusMessage
                }
                getString(R.string.notif_downloading, percent, bytesInfo)
            }
            else -> task.statusMessage.ifBlank { getString(R.string.notif_preparing) }
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_notif_download)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setProgress(100, percent, !waitingWifi && !waitingNet && percent <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent())

        if (task != null) {
            if (task.status == TaskStatus.PAUSED) {
                builder.addAction(
                    R.drawable.ic_notif_play,
                    getString(R.string.action_resume),
                    serviceIntent(ACTION_RESUME_TASK, task.id, 12)
                )
            } else {
                builder.addAction(
                    R.drawable.ic_notif_pause,
                    getString(R.string.action_pause),
                    serviceIntent(ACTION_PAUSE_TASK, task.id, 11)
                )
            }
            builder.addAction(
                R.drawable.ic_notif_cancel,
                getString(R.string.action_cancel),
                serviceIntent(ACTION_CANCEL_TASK, task.id, 13)
            )
        }
        return builder.build()
    }

    private fun showResultNotification(ok: Boolean, text: String, taskId: Int) {
        val notification = NotificationCompat.Builder(this, CHANNEL_RESULT)
            .setSmallIcon(if (ok) R.drawable.ic_notif_done else R.drawable.ic_notif_error)
            .setContentTitle(
                getString(if (ok) R.string.notif_completed_title else R.string.notif_failed_title)
            )
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        getSystemService(NotificationManager::class.java).notify(RESULT_ID_BASE + taskId, notification)
    }

    private fun serviceIntent(action: String, taskId: Long, requestCode: Int): PendingIntent {
        val intent = Intent(this, DownloadService::class.java)
            .setAction(action)
            .putExtra(EXTRA_TASK_ID, taskId)
        return PendingIntent.getService(
            this,
            requestCode + taskId.toInt(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    // ---------- WakeLock ----------

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Velo:DownloadQueue")
        lock.setReferenceCounted(false)
        lock.acquire(2 * 60 * 60 * 1000L)
        wakeLock = lock
    }

    private fun releaseWakeLock() {
        val lock = wakeLock
        if (lock != null && lock.isHeld) {
            lock.release()
        }
        wakeLock = null
    }

    override fun onDestroy() {
        defaultNetworkCallback?.let { cb ->
            runCatching {
                getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb)
            }
        }
        wifiNetworkCallback?.let { cb ->
            runCatching {
                getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb)
            }
        }
        timerJobs.values.forEach { it.cancel() }
        timerJobs.clear()
        sessions.values.forEach { it.pause(waitingForNetwork = true) }
        sessions.clear()
        sessionEngines.clear()
        QueueRuntimeState.taskTelemetry.value = emptyMap()
        QueueRuntimeState.activeRunningCount.value = 0
        runCatching { TorrentEngine.shutdown() }
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_WAKE_QUEUE = "com.mediaarchiver.WAKE_QUEUE"
        const val ACTION_PAUSE_TASK = "com.mediaarchiver.PAUSE_TASK"
        const val ACTION_RESUME_TASK = "com.mediaarchiver.RESUME_TASK"
        const val ACTION_CANCEL_TASK = "com.mediaarchiver.CANCEL_TASK"
        const val ACTION_REFRESH_LINK = "com.mediaarchiver.REFRESH_LINK"
        const val ACTION_PAUSE_ALL = "com.mediaarchiver.PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.mediaarchiver.RESUME_ALL"
        const val ACTION_CANCEL_ALL = "com.mediaarchiver.CANCEL_ALL"

        private const val EXTRA_TASK_ID = "task_id"
        private const val CHANNEL_PROGRESS = "velo_download_progress"
        private const val CHANNEL_RESULT = "velo_download_result"
        private const val NOTIF_ID = 1001
        private const val RESULT_ID_BASE = 2000

        fun wakeQueue(ctx: Context) {
            val intent = Intent(ctx, DownloadService::class.java).setAction(ACTION_WAKE_QUEUE)
            runCatching { ContextCompat.startForegroundService(ctx, intent) }
        }

        fun pauseTask(ctx: Context, taskId: Long) {
            sendAction(ctx, ACTION_PAUSE_TASK, taskId)
        }

        fun resumeTask(ctx: Context, taskId: Long) {
            val intent = Intent(ctx, DownloadService::class.java)
                .setAction(ACTION_RESUME_TASK)
                .putExtra(EXTRA_TASK_ID, taskId)
            runCatching { ContextCompat.startForegroundService(ctx, intent) }
        }

        fun cancelTask(ctx: Context, taskId: Long) {
            sendAction(ctx, ACTION_CANCEL_TASK, taskId)
        }

        fun refreshTaskLink(ctx: Context, taskId: Long) {
            val intent = Intent(ctx, DownloadService::class.java)
                .setAction(ACTION_REFRESH_LINK)
                .putExtra(EXTRA_TASK_ID, taskId)
            runCatching { ContextCompat.startForegroundService(ctx, intent) }
        }

        fun pauseAll(ctx: Context) {
            sendAction(ctx, ACTION_PAUSE_ALL, -1L)
        }

        fun resumeAll(ctx: Context) {
            val intent = Intent(ctx, DownloadService::class.java).setAction(ACTION_RESUME_ALL)
            runCatching { ContextCompat.startForegroundService(ctx, intent) }
        }

        fun cancelAll(ctx: Context) {
            val intent = Intent(ctx, DownloadService::class.java).setAction(ACTION_CANCEL_ALL)
            runCatching { ContextCompat.startForegroundService(ctx, intent) }
        }

        private fun sendAction(ctx: Context, action: String, taskId: Long) {
            val intent = Intent(ctx, DownloadService::class.java).setAction(action)
            if (taskId > 0) intent.putExtra(EXTRA_TASK_ID, taskId)
            runCatching { ctx.startService(intent) }
        }
    }
}
