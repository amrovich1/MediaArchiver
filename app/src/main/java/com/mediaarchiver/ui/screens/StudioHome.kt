package com.mediaarchiver.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.PhotoSizeSelectSmall
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloProCrownBadge

/** One header for the Studio home and every tool, with room for Arabic ascenders. */
@Composable
internal fun StudioHeader(title: String, hint: String, showCrown: Boolean, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("studio_back_button")) {
            Icon(VeloIcons.Back, contentDescription = null, tint = VeloDS.colors.textPrimary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                title,
                style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
                color = VeloDS.colors.textPrimary
            )
            Text(hint, style = VeloDS.type.caption.copy(lineHeight = 1.6.em), color = VeloDS.colors.textSecondary)
        }
        if (showCrown) VeloProCrownBadge(size = 20.dp)
    }
}

internal fun studioHint(tab: StudioToolTab, ar: Boolean): String = when (tab) {
    StudioToolTab.CONVERT -> if (ar) "غيّر صيغة الفيديو أو دوّره أو اكتمه" else "Change format, rotate or mute a video"
    StudioToolTab.TRIM -> if (ar) "احتفظ بالجزء الذي تريده فقط" else "Keep only the part you want"
    StudioToolTab.COMPRESS -> if (ar) "صغّر الملفات، واعمل ZIP أو فكّه" else "Shrink files, make or open a ZIP"
    StudioToolTab.AUDIO -> if (ar) "استخرج الصوت أو حوّل صيغته" else "Extract or convert audio"
    StudioToolTab.SUBTITLES -> if (ar) "ملفات الترجمة للفيديو" else "Subtitle files for your video"
    StudioToolTab.GIF -> if (ar) "حوّل مقطعاً إلى صورة متحركة" else "Turn a clip into a moving picture"
}

private data class Tile(val tab: StudioToolTab, val label: String, val icon: ImageVector)

@Composable
internal fun StudioHome(ar: Boolean, onOpen: (StudioToolTab) -> Unit) {
    val video = listOf(
        Tile(StudioToolTab.CONVERT, if (ar) "تحويل" else "Convert", VeloIcons.Convert),
        Tile(StudioToolTab.TRIM, if (ar) "قص" else "Trim", VeloIcons.Clip),
        Tile(StudioToolTab.SUBTITLES, if (ar) "ترجمة" else "Subtitles", VeloIcons.Subtitles)
    )
    val audio = listOf(Tile(StudioToolTab.AUDIO, if (ar) "استخراج وتحويل" else "Extract & convert", VeloIcons.Music))
    val image = listOf(
        Tile(StudioToolTab.GIF, "GIF", Icons.Rounded.GifBox),
        Tile(StudioToolTab.COMPRESS, if (ar) "تصغير صورة" else "Shrink image", Icons.Rounded.PhotoSizeSelectSmall)
    )
    val files = listOf(Tile(StudioToolTab.COMPRESS, if (ar) "ضغط و ZIP" else "Compress & ZIP", Icons.Rounded.FolderZip))

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section(if (ar) "فيديو" else "Video", video, Color(0xFF1CB0F6), onOpen)
        Section(if (ar) "صوت" else "Audio", audio, Color(0xFFA560E8), onOpen)
        Section(if (ar) "صور" else "Images", image, Color(0xFF58A700), onOpen)
        Section(if (ar) "ملفات" else "Files", files, Color(0xFFE08600), onOpen)
    }
}

@Composable
private fun Section(title: String, tiles: List<Tile>, color: Color, onOpen: (StudioToolTab) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = VeloDS.type.title.copy(lineHeight = 1.5.em), color = VeloDS.colors.textPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.forEach { tile -> ToolTile(tile, color, Modifier.weight(1f)) { onOpen(tile.tab) } }
        }
    }
}

@Composable
private fun ToolTile(tile: Tile, color: Color, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduce = VeloDS.reduceMotion
    val scale by animateFloatAsState(
        if (pressed && !reduce) 0.95f else 1f,
        animationSpec = VeloMotion.bouncySpring(reduce),
        label = "studio_tile"
    )
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .background(color.copy(alpha = 0.12f), shape)
            .border(2.dp, color.copy(alpha = 0.55f), shape)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .testTag("studio_tab_${tile.tab.name.lowercase()}_${tile.label}")
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(tile.icon, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
        Text(
            tile.label,
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
            color = VeloDS.colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}
