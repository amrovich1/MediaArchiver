package com.mediaarchiver

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.mediaarchiver.engine.cleanUrl
import com.mediaarchiver.engine.extractAllUrls
import com.mediaarchiver.ui.navigation.VeloApp

class MainActivity : FragmentActivity() {

    private val sharedUrl = mutableStateOf<String?>(null)
    private val requestedTab = mutableStateOf<String?>(null)
    private val clipboardCaptureTrigger = mutableIntStateOf(0)
    private val isInPipMode = mutableStateOf(false)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        checkAndShowCrashReport()

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
        addOnNewIntentListener { newIntent -> handleIncomingIntent(newIntent) }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            VeloApp(
                sharedUrl = sharedUrl,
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
                    .setPositiveButton("نسخ") { _, _ ->
                        val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("CrashLog", content))
                        Toast.makeText(this, "تم نسخ تقرير الخطأ", Toast.LENGTH_SHORT).show()
                        crashFile.delete()
                    }
                    .setNegativeButton("حذف") { _, _ ->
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

    private fun handleIncomingIntent(i: Intent?) {
        if (i == null) return

        val tab = i.getStringExtra(EXTRA_SHORTCUT_TAB)
        if (!tab.isNullOrBlank()) {
            requestedTab.value = tab
        }

        if (i.action == ACTION_CAPTURE_CLIPBOARD) {
            requestedTab.value = "capture"
            clipboardCaptureTrigger.intValue += 1
            return
        }

        when (i.action) {
            Intent.ACTION_SEND -> {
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

    companion object {
        const val ACTION_CAPTURE_CLIPBOARD = "com.mediaarchiver.action.CAPTURE_CLIPBOARD"
        const val EXTRA_SHORTCUT_TAB = "velo_shortcut_tab"
    }
}
