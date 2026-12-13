package com.mediaarchiver.system

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.mediaarchiver.MainActivity
import com.mediaarchiver.R
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.db.VeloDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class VeloGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dao = VeloDatabase.getInstance(context).downloadTaskDao()
        val activeTasks = runCatching { dao.getAllActiveQueueTasks() }.getOrDefault(emptyList())
        val downloading = activeTasks.firstOrNull { it.status == TaskStatus.DOWNLOADING }
            ?: activeTasks.firstOrNull { it.status == TaskStatus.QUEUED }

        provideContent {
            VeloWidgetBody(
                context = context,
                activeCount = activeTasks.size,
                activeTitle = downloading?.title.orEmpty(),
                progress = downloading?.progress ?: 0f
            )
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    VeloGlanceWidget().updateAll(context.applicationContext)
                }
            }
        }
    }
}

@Composable
private fun VeloWidgetBody(
    context: Context,
    activeCount: Int,
    activeTitle: String,
    progress: Float
) {
    val bg = ColorProvider(Color(0xFF10131A))
    val cardBg = ColorProvider(Color(0xFF1D2330))
    val accent = ColorProvider(Color(0xFF2DD4BF))
    val onAccent = ColorProvider(Color(0xFF042F2E))
    val textPrimary = ColorProvider(Color(0xFFF3F6FA))
    val textMuted = ColorProvider(Color(0xFF9AA5B4))

    val captureIntent = Intent(context, MainActivity::class.java).apply {
        action = MainActivity.ACTION_CAPTURE_CLIPBOARD
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
    val queueIntent = Intent(context, MainActivity::class.java).apply {
        putExtra(MainActivity.EXTRA_SHORTCUT_TAB, "queue")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bg)
            .cornerRadius(20.dp)
            .padding(14.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Text(
                text = "Velo",
                style = TextStyle(
                    color = accent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Box(
                modifier = GlanceModifier
                    .background(cardBg)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (activeCount > 0) {
                        context.getString(R.string.widget_active_count, activeCount)
                    } else {
                        context.getString(R.string.widget_idle_status)
                    },
                    style = TextStyle(color = textMuted, fontSize = 11.sp)
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        if (activeTitle.isNotBlank()) {
            Text(
                text = activeTitle,
                maxLines = 1,
                style = TextStyle(
                    color = textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            LinearProgressIndicator(
                progress = progress.coerceIn(0f, 1f),
                modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                color = accent,
                backgroundColor = cardBg
            )
        } else {
            Text(
                text = context.getString(R.string.widget_ready_subtitle),
                maxLines = 1,
                style = TextStyle(color = textMuted, fontSize = 12.sp)
            )
        }

        Spacer(modifier = GlanceModifier.height(10.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .background(accent)
                    .cornerRadius(12.dp)
                    .clickable(actionStartActivity(captureIntent))
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = context.getString(R.string.widget_paste_capture),
                    style = TextStyle(
                        color = onAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Spacer(modifier = GlanceModifier.width(8.dp))
            Box(
                modifier = GlanceModifier
                    .background(cardBg)
                    .cornerRadius(12.dp)
                    .clickable(actionStartActivity(queueIntent))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = context.getString(R.string.nav_queue),
                    style = TextStyle(
                        color = textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }
    }
}

class VeloGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = VeloGlanceWidget()
}
