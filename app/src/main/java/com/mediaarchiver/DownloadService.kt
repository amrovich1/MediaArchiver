package com.mediaarchiver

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
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.DownloadTaskDao
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.db.VeloDatabase
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.data.prefs.UserPreferences
import com.mediaarchiver.domain.ErrorDiagnostics
import com.mediaarchiver.engine.DownloadCancelledException
import com.mediaarchiver.engine.DownloadFailedException
import com.mediaarchiver.engine.DownloadSession
import com.mediaarchiver.engine.DownloadSpec
import com.mediaarchiver.engine.Downloader
import com.mediaarchiver.engine.ProgressUpdate
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.engine.parseExtraClipsSpec
import com.mediaarchiver.worker.QueueScheduleWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

object QueueRuntimeState {
    val waitingForWifi = MutableStateFlow(false)
    val waitingForCharging = MutableStateFlow(false)
    val activeRunningCount = MutableStateFlow(0)
}

class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var dao: DownloadTaskDao
    private lateinit var settingsStore: SettingsDataStore

    private val sessions = ConcurrentHashMap<Long, DownloadSession>()
    private val dispatchMutex = Mutex()

    @Volatile
    private var currentPrefs = UserPreferences()

    @Volatile
    private var lastNotifyMs = 0L

    @Volatile
    private var foregroundStarted = false

    private var wakeLock: PowerManager.WakeLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        dao = VeloDatabase.getInstance(applicationContext).downloadTaskDao()
        settingsStore = SettingsDataStore(applicationContext)
        createChannels()
        registerWifiMonitor()

        scope.launch {
            dao.recoverInterruptedDownloads()
            settingsStore.preferences.collect { prefs ->
                currentPrefs = prefs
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

    private suspend fun dispatchNextTasks() {
        dispatchMutex.withLock {
            currentPrefs = settingsStore.preferences.first()

            if (currentPrefs.wifiOnly && !isOnWifi()) {
                QueueRuntimeState.waitingForWifi.value = true
                // Pause actively running sessions when Wi-Fi is lost under wifiOnly mode
                val runningIds = sessions.keys.toList()
                for (id in runningIds) {
                    sessions[id]?.pause()
                    dao.updateStatus(id, TaskStatus.PAUSED, getString(R.string.queue_wifi_waiting))
                }
                updateActiveStateAndNotification()
                return
            } else {
                QueueRuntimeState.waitingForWifi.value = false
            }

            val now = System.currentTimeMillis()
            val chargingNow = isCharging()
            val activeRunning = sessions.values.count { !it.isPaused() }
            val slots = (currentPrefs.maxConcurrentDownloads - activeRunning).coerceAtLeast(0)
            val candidates = dao.getNextQueued(15)

            var launched = 0
            var earliestFutureMs = Long.MAX_VALUE
            var waitingChargingAny = false

            for (task in candidates) {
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
                    launched < slots -> {
                        launchTaskSession(task)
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

        val effectiveTemplate = task.filenameTemplate.ifBlank { currentPrefs.filenameTemplate }
        val effectiveSpeedLimit = if (task.speedLimitKbps > 0) {
            task.speedLimitKbps
        } else {
            currentPrefs.globalSpeedLimitKbps
        }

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
            concurrentFragments = currentPrefs.concurrentFragments
        )

        dao.updateStatus(task.id, TaskStatus.DOWNLOADING, getString(R.string.notif_preparing))
        acquireWakeLock()

        val listener = object : DownloadSession.Listener {
            @Volatile
            private var lastDbProgressMs = 0L

            @Volatile
            private var lastDbFraction = -1f

            override fun onStatus(text: String) {
                scope.launch {
                    val current = dao.getById(task.id)
                    if (current?.status == TaskStatus.DOWNLOADING) {
                        dao.updateStatus(task.id, TaskStatus.DOWNLOADING, text)
                        throttledNotify(current)
                    }
                }
            }

            override fun onProgress(update: ProgressUpdate) {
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

        val session = DownloadSession(applicationContext, spec, listener)
        sessions[task.id] = session
        QueueRuntimeState.activeRunningCount.value = sessions.size

        scope.launch {
            runSession(task, session)
        }
    }

    private suspend fun runSession(task: DownloadTaskEntity, session: DownloadSession) {
        var successMessage: String? = null
        var cancelled = false
        var errorText: String? = null
        var scheduledAutoRetry = false

        try {
            val saved = session.run()
            dao.markCompleted(
                id = task.id,
                outputUri = saved.contentUri,
                displayPath = saved.displayPath,
                fileSize = saved.fileSizeBytes,
                completedAt = System.currentTimeMillis(),
                message = saved.displayPath
            )
            successMessage = "${task.title}\n${saved.displayPath}"
        } catch (_: DownloadCancelledException) {
            cancelled = true
            dao.deleteById(task.id)
        } catch (e: Exception) {
            val reason = shortReason(e)
            val advice = ErrorDiagnostics.classify(reason)
            if (advice.isTransientForAutoRetry && task.retryCount < 2) {
                val attemptNum = task.retryCount + 1
                scheduledAutoRetry = true
                dao.incrementRetryCount(task.id)
                dao.updateStatus(
                    task.id,
                    TaskStatus.QUEUED,
                    getString(R.string.queue_retrying_fmt, attemptNum, 2)
                )
                delay(if (attemptNum == 1) 3_000L else 8_000L)
            } else {
                errorText = reason
                dao.markFailed(
                    id = task.id,
                    error = errorText,
                    message = errorText,
                    failedAt = System.currentTimeMillis()
                )
            }
        } finally {
            sessions.remove(task.id)
            QueueRuntimeState.activeRunningCount.value = sessions.size
        }

        if (!scheduledAutoRetry) {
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
            active.pause()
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

    private suspend fun handlePauseAll() {
        sessions.values.forEach { it.pause() }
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
        for (task in activeQueue) {
            Downloader.taskDir(applicationContext, task.id).deleteRecursively()
        }
        dao.deleteAllActiveQueue()
        QueueRuntimeState.waitingForWifi.value = false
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
        if (running.isEmpty() && !hasImmediateQueued && sessions.isEmpty()) {
            releaseWakeLock()
            withContext(Dispatchers.Main) {
                foregroundStarted = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun shortReason(e: Exception): String {
        val text = e.message ?: "Unknown error"
        if (e is DownloadFailedException) return text.take(800)
        return (text.lines().lastOrNull { it.isNotBlank() } ?: "Unknown error").take(300)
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

    private fun isOnWifi(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun registerWifiMonitor() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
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
        networkCallback = cb
        runCatching { cm.registerNetworkCallback(request, cb) }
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
        val activeCount = sessions.size

        val percent = ((task?.progress ?: 0f) * 100f).toInt().coerceIn(0, 100)
        val title = if (task != null) {
            if (activeCount > 1) "${getString(R.string.app_name)} ($activeCount)" else task.title.take(40)
        } else {
            getString(R.string.app_name)
        }

        val body = when {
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
            .setProgress(100, percent, !waitingWifi && percent <= 0)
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
        networkCallback?.let { cb ->
            runCatching {
                getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb)
            }
        }
        sessions.values.forEach { it.cancel() }
        sessions.clear()
        QueueRuntimeState.activeRunningCount.value = 0
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_WAKE_QUEUE = "com.mediaarchiver.WAKE_QUEUE"
        const val ACTION_PAUSE_TASK = "com.mediaarchiver.PAUSE_TASK"
        const val ACTION_RESUME_TASK = "com.mediaarchiver.RESUME_TASK"
        const val ACTION_CANCEL_TASK = "com.mediaarchiver.CANCEL_TASK"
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
