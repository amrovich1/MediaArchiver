package com.mediaarchiver

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.mediaarchiver.di.VeloAppContainer
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.engine.cleanUrl
import com.mediaarchiver.engine.extractAllUrls
import com.mediaarchiver.ui.navigation.VeloApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {

    private val sharedUrl = mutableStateOf<String?>(null)
    private val requestedTab = mutableStateOf<String?>(null)
    private val clipboardCaptureTrigger = mutableIntStateOf(0)
    private val isInPipMode = mutableStateOf(false)
    private val isPrefsReady = mutableStateOf(false)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val settingsStore = VeloAppContainer.from(applicationContext).settingsStore
        if (!settingsStore.isPreloaded()) {
            settingsStore.preloadBlocking(timeoutMs = 350L)
        }
        isPrefsReady.value = true
        splashScreen.setKeepOnScreenCondition { !isPrefsReady.value }

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        checkAndShowCrashReport()

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
        addOnNewIntentListener { newIntent -> handleIncomingIntent(newIntent) }

        setContent {
            val prefs by settingsStore.preferences.collectAsStateWithLifecycle(
                initialValue = settingsStore.getCachedOrDefault()
            )
            LaunchedEffect(prefs.hideInRecents) {
                if (prefs.hideInRecents) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            val windowSizeClass = calculateWindowSizeClass(this)
            VeloApp(
                sharedUrl = sharedUrl,
                requestedTab = requestedTab,
                clipboardCaptureTrigger = clipboardCaptureTrigger,
                widthSizeClass = windowSizeClass.widthSizeClass,
                isInPipMode = isInPipMode.value
            )
        }
    }

    private fun checkAndShowCrashReport() {
        val crashFile = java.io.File(filesDir, "crash.txt")
        if (crashFile.exists()) {
            val content = runCatching { crashFile.readText() }.getOrNull()
            if (!content.isNullOrBlank()) {
                android.app.AlertDialog.Builder(this)
                    .setTitle("App Crash Report")
                    .setMessage(content)
                    .setPositiveButton("Copy") { _, _ ->
                        val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("CrashLog", content))
                        Toast.makeText(this, "Crash log copied", Toast.LENGTH_SHORT).show()
                        crashFile.delete()
                    }
                    .setNegativeButton("Delete") { _, _ ->
                        crashFile.delete()
                    }
                    .setCancelable(false)
                    .show()
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode.value = isInPictureInPictureMode
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSharedImageUris(i: Intent): List<Uri> {
        val result = LinkedHashSet<Uri>()
        if (Build.VERSION.SDK_INT >= 33) {
            i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)?.let { result.add(it) }
            i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)?.let { result.addAll(it) }
        } else {
            (i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let { result.add(it) }
            (i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM))?.let { result.addAll(it) }
        }
        val clip = i.clipData
        if (clip != null) {
            for (idx in 0 until clip.itemCount) {
                clip.getItemAt(idx)?.uri?.let { uri ->
                    val mime = contentResolver.getType(uri).orEmpty()
                    if (mime.startsWith("image/", ignoreCase = true) ||
                        i.type?.startsWith("image/", ignoreCase = true) == true
                    ) {
                        result.add(uri)
                    }
                }
            }
        }
        return result.toList()
    }

    private fun handleIncomingIntent(i: Intent?) {
        if (i == null) return

        val tab = i.getStringExtra(EXTRA_SHORTCUT_TAB)
        if (!tab.isNullOrBlank()) {
            requestedTab.value = tab
        }

        val forwardedShare = i.getStringExtra(EXTRA_SHARED_TEXT)
        if (!forwardedShare.isNullOrBlank()) {
            sharedUrl.value = forwardedShare
            return
        }

        if (i.action == ACTION_CAPTURE_CLIPBOARD) {
            requestedTab.value = "capture"
            clipboardCaptureTrigger.intValue += 1
            return
        }

        when (i.action) {
            Intent.ACTION_VIEW -> {
                val dataUri = i.data
                val dataStr = dataUri?.toString().orEmpty()
                when {
                    dataStr.startsWith("magnet:", ignoreCase = true) -> {
                        sharedUrl.value = dataStr
                    }
                    dataStr.startsWith("http://", ignoreCase = true) ||
                        dataStr.startsWith("https://", ignoreCase = true) ||
                        dataStr.startsWith("ftp://", ignoreCase = true) -> {
                        sharedUrl.value = cleanUrl(dataStr) ?: dataStr
                    }
                    dataUri != null && (
                        dataStr.endsWith(".torrent", ignoreCase = true) ||
                            i.type.equals("application/x-bittorrent", ignoreCase = true) ||
                            contentResolver.getType(dataUri).equals("application/x-bittorrent", ignoreCase = true)
                        ) -> {
                        sharedUrl.value = dataStr
                    }
                    else -> {
                        val candidate = cleanUrl(dataStr)
                        if (candidate != null) {
                            sharedUrl.value = candidate
                        }
                    }
                }
            }

            Intent.ACTION_SEND -> {
                val imageUris = if (i.type?.startsWith("image/", ignoreCase = true) == true) {
                    extractSharedImageUris(i)
                } else emptyList()

                if (imageUris.isNotEmpty()) {
                    saveSharedImagesAsync(imageUris)
                    return
                }

                val text = i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                val all = extractAllUrls(text)
                if (all.size > 1) {
                    sharedUrl.value = all.joinToString("\n")
                } else {
                    val single = all.firstOrNull() ?: cleanUrl(i.dataString)
                    if (single != null) {
                        sharedUrl.value = single
                    } else {
                        Toast.makeText(this, getString(R.string.status_shared_no_url), Toast.LENGTH_SHORT).show()
                    }
                }
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                val imageUris = if (i.type?.startsWith("image/", ignoreCase = true) == true) {
                    extractSharedImageUris(i)
                } else emptyList()

                if (imageUris.isNotEmpty()) {
                    saveSharedImagesAsync(imageUris)
                    return
                }

                val parts = ArrayList<String>()
                i.getCharSequenceArrayListExtra(Intent.EXTRA_TEXT)?.forEach { parts.add(it.toString()) }
                i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.let { parts.add(it.toString()) }
                val clip = i.clipData
                if (clip != null) {
                    for (idx in 0 until clip.itemCount) {
                        clip.getItemAt(idx)?.text?.let { parts.add(it.toString()) }
                    }
                }
                val urls = extractAllUrls(parts.joinToString("\n"))
                if (urls.isNotEmpty()) {
                    sharedUrl.value = urls.joinToString("\n")
                } else {
                    Toast.makeText(this, getString(R.string.status_shared_no_url), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun saveSharedImagesAsync(uris: List<Uri>) {
        lifecycleScope.launch {
            val savedCount = withContext(Dispatchers.IO) {
                DirectDownloader.saveSharedImagesToDownloads(applicationContext, uris)
            }
            val msg = if (savedCount > 0) {
                getString(R.string.status_shared_images_saved_fmt, savedCount)
            } else {
                getString(R.string.status_shared_images_failed)
            }
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        const val ACTION_CAPTURE_CLIPBOARD = "com.mediaarchiver.action.CAPTURE_CLIPBOARD"
        const val EXTRA_SHORTCUT_TAB = "velo_shortcut_tab"
        const val EXTRA_SHARED_TEXT = "velo_forwarded_shared_text"
    }
}
