package com.mediaarchiver.ui.components

import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.mediaarchiver.R
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.theme.str
import kotlin.math.roundToInt

internal fun Context.findComponentActivity(): ComponentActivity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is ComponentActivity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

internal fun buildSafePipParams(
    exoPlayer: ExoPlayer?,
    autoEnter: Boolean
): PictureInPictureParams {
    val builder = PictureInPictureParams.Builder()
    val videoSize = exoPlayer?.videoSize
    if (videoSize != null && videoSize != VideoSize.UNKNOWN && videoSize.width > 0 && videoSize.height > 0) {
        // Android requires PiP aspect ratio within [1:2.39 .. 2.39:1]
        val rawRatio = videoSize.width.toFloat() / videoSize.height.toFloat()
        val safeRatio = rawRatio.coerceIn(0.45f, 2.35f)
        val w = (safeRatio * 100f).roundToInt().coerceAtLeast(45)
        builder.setAspectRatio(Rational(w, 100))
    } else {
        builder.setAspectRatio(Rational(16, 9))
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnter)
    }
    return builder.build()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaybackSpeedSheet(
    visible: Boolean,
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)

    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text(
            text = str(R.string.player_speed_title),
            style = VeloDS.type.headline,
            color = colors.textPrimary
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            speeds.forEach { spd ->
                val label = if (spd == 1.0f) "1.0x" else "${spd}x"
                VeloChip(
                    label = label,
                    selected = kotlin.math.abs(currentSpeed - spd) < 0.01f,
                    numeric = true,
                    onClick = {
                        onSelectSpeed(spd)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("player_speed_$spd")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(
    visible: Boolean,
    activeRemainingMs: Long?,
    onSelectMinutes: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val options = listOf(0, 15, 30, 45, 60)

    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text(
            text = str(R.string.player_sleep_title),
            style = VeloDS.type.headline,
            color = colors.textPrimary
        )
        if (activeRemainingMs != null) {
            val mins = ((activeRemainingMs / 1000L) / 60L).toInt()
            val secs = ((activeRemainingMs / 1000L) % 60L).toInt()
            Text(
                text = str(R.string.player_sleep_active, String.format("%d:%02d", mins, secs)),
                style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
                color = colors.accent
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            options.forEach { mins ->
                val label = if (mins == 0) str(R.string.player_sleep_off) else str(R.string.player_sleep_minutes, mins)
                VeloChip(
                    label = label,
                    selected = (mins == 0 && activeRemainingMs == null),
                    onClick = {
                        onSelectMinutes(mins)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("player_sleep_$mins")
                )
            }
        }
    }
}
