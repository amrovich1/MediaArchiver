package com.mediaarchiver.system

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.mediaarchiver.MainActivity
import com.mediaarchiver.R
import com.mediaarchiver.data.db.VeloDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class VeloQuickTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        scope.launch {
            val activeCount = runCatching {
                VeloDatabase.getInstance(applicationContext)
                    .downloadTaskDao()
                    .getAllActiveQueueTasks()
                    .size
            }.getOrDefault(0)

            val tile = qsTile ?: return@launch
            tile.label = getString(R.string.quick_tile_label)
            tile.subtitle = if (activeCount > 0) {
                getString(R.string.widget_active_count, activeCount)
            } else {
                getString(R.string.quick_tile_subtitle_idle)
            }
            tile.state = if (activeCount > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_CAPTURE_CLIPBOARD
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(
                this,
                401,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
