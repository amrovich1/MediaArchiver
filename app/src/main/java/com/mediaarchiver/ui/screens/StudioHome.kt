package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloGradientTileCard
import com.mediaarchiver.ui.designsystem.VeloIconButton
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloProCrownBadge
import com.mediaarchiver.ui.designsystem.VeloSectionIconBadge
import com.mediaarchiver.ui.designsystem.veloIdleFloat
import com.mediaarchiver.ui.designsystem.veloStaggeredAppear

internal enum class StudioCompressFocus { IMAGE, FILES }

internal fun studioTabColor(
    tab: StudioToolTab,
    focus: StudioCompressFocus = StudioCompressFocus.FILES
): Color = when (tab) {
    StudioToolTab.CONVERT -> Color(0xFF1CB0F6)
    StudioToolTab.TRIM -> Color(0xFFF97316)
    StudioToolTab.SUBTITLES -> Color(0xFF06B6D4)
    StudioToolTab.AUDIO -> Color(0xFFA560E8)
    StudioToolTab.GIF -> Color(0xFF58CC02)
    StudioToolTab.COMPRESS -> if (focus == StudioCompressFocus.IMAGE) Color(0xFF58A700) else Color(0xFFE08600)
}

internal fun studioToolTitle(
    tab: StudioToolTab,
    focus: StudioCompressFocus,
    ar: Boolean
): String = when {
    tab == StudioToolTab.COMPRESS && focus == StudioCompressFocus.IMAGE ->
        if (ar) "تصغير الصور" else "Shrink Images"
    tab == StudioToolTab.COMPRESS ->
        if (ar) "ضغط و ZIP" else "Compress & ZIP"
    else -> if (ar) tab.titleAr else tab.titleEn
}

internal fun studioToolIcon(
    tab: StudioToolTab,
    focus: StudioCompressFocus
): ImageVector = when {
    tab == StudioToolTab.COMPRESS && focus == StudioCompressFocus.IMAGE -> VeloIcons.ShrinkImage
    tab == StudioToolTab.COMPRESS -> VeloIcons.ArchiveZip
    else -> tab.icon
}

/** Unified 3D floating icon badge delegating to VeloSectionIconBadge. */
@Composable
internal fun StudioIconBadge(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 22.dp,
    cornerRadius: Dp = 13.dp,
    idlePhaseSeed: String = ""
) {
    VeloSectionIconBadge(
        icon = icon,
        color = color,
        modifier = modifier,
        size = size,
        iconSize = iconSize,
        cornerRadius = cornerRadius,
        idlePhaseSeed = idlePhaseSeed
    )
}

/** Unified 3D Mimo/Duolingo icon button delegating to VeloIconButton. */
@Composable
internal fun StudioIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    tintedFilled: Boolean = false,
    enabled: Boolean = true,
    visualSize: Dp = 38.dp,
    iconSize: Dp = 20.dp
) {
    VeloIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        accentColor = accentColor,
        tintedFilled = tintedFilled,
        enabled = enabled,
        visualSize = visualSize,
        iconSize = iconSize
    )
}

/** One header for the Studio home and every tool, with generous room for Arabic ascenders. */
@Composable
internal fun StudioHeader(
    title: String,
    hint: String,
    showCrown: Boolean,
    onBack: () -> Unit,
    accentColor: Color = Color(0xFF1CB0F6),
    icon: ImageVector? = null,
    backContentDescription: String = "Back"
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioIconButton(
            icon = VeloIcons.Back,
            contentDescription = backContentDescription,
            onClick = onBack,
            accentColor = accentColor,
            modifier = Modifier.testTag("studio_back_button")
        )
        if (icon != null) {
            StudioIconBadge(
                icon = icon,
                color = accentColor,
                size = 38.dp,
                iconSize = 20.dp,
                cornerRadius = 12.dp,
                idlePhaseSeed = title
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
                color = VeloDS.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = hint,
                style = VeloDS.type.caption.copy(lineHeight = 1.55.em),
                color = VeloDS.colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showCrown) {
            Box(modifier = Modifier.veloIdleFloat(amplitudeDp = 1.5f, periodMs = 2900)) {
                VeloProCrownBadge(size = 22.dp)
            }
        }
    }
}

internal fun studioHint(
    tab: StudioToolTab,
    ar: Boolean,
    focus: StudioCompressFocus = StudioCompressFocus.FILES
): String = when {
    tab == StudioToolTab.COMPRESS && focus == StudioCompressFocus.IMAGE ->
        if (ar) "صغّر صورة واحدة أو عدة صور بجودة تختارها" else "Shrink one or multiple images at your chosen quality"
    tab == StudioToolTab.CONVERT ->
        if (ar) "غيّر صيغة الفيديو أو دوّره أو اكتمه (متعدد)" else "Convert, rotate or mute videos (multi-file)"
    tab == StudioToolTab.TRIM ->
        if (ar) "احتفظ بالجزء الذي تريده من الفيديو" else "Keep only the part you want"
    tab == StudioToolTab.COMPRESS ->
        if (ar) "اضغط الملفات، اصنع ZIP، أو فك الأرشيفات" else "Compress files, make a ZIP, or extract archives"
    tab == StudioToolTab.AUDIO ->
        if (ar) "استخرج الصوت أو حوّل صيغته لملف أو عدة ملفات" else "Extract or convert audio for one or more files"
    tab == StudioToolTab.SUBTITLES ->
        if (ar) "أضف، استخرج، حوّل أو زامن ملفات الترجمة" else "Add, extract, convert or sync subtitle files"
    else ->
        if (ar) "حوّل مقطعاً إلى صورة متحركة GIF" else "Turn a clip into a moving GIF"
}

private data class Tile(
    val tab: StudioToolTab,
    val focus: StudioCompressFocus,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color
)

@Composable
internal fun StudioHome(
    ar: Boolean,
    onOpen: (StudioToolTab, StudioCompressFocus) -> Unit
) {
    val video = listOf(
        Tile(StudioToolTab.CONVERT, StudioCompressFocus.FILES, if (ar) "تحويل" else "Convert", if (ar) "MP4 / تدوير" else "MP4 / Rotate", VeloIcons.Convert, Color(0xFF1CB0F6)),
        Tile(StudioToolTab.TRIM, StudioCompressFocus.FILES, if (ar) "قص" else "Trim", if (ar) "تحديد المقطع" else "Clip range", VeloIcons.Clip, Color(0xFFF97316)),
        Tile(StudioToolTab.SUBTITLES, StudioCompressFocus.FILES, if (ar) "ترجمة" else "Subtitles", if (ar) "SRT / دمج" else "SRT / Sync", VeloIcons.Subtitles, Color(0xFF06B6D4))
    )
    val audio = listOf(
        Tile(StudioToolTab.AUDIO, StudioCompressFocus.FILES, if (ar) "استخراج وتحويل الصوت" else "Extract & convert audio", if (ar) "M4A / WAV متعدد" else "Batch M4A / WAV", VeloIcons.Music, Color(0xFFA560E8))
    )
    val image = listOf(
        Tile(StudioToolTab.GIF, StudioCompressFocus.FILES, if (ar) "صنع GIF" else "Make GIF", if (ar) "صورة متحركة" else "Animated clip", VeloIcons.Gif, Color(0xFF4BB800)),
        Tile(StudioToolTab.COMPRESS, StudioCompressFocus.IMAGE, if (ar) "تصغير الصور" else "Shrink images", if (ar) "جودة مرنة" else "Quality control", VeloIcons.ShrinkImage, Color(0xFF16A34A))
    )
    val files = listOf(
        Tile(StudioToolTab.COMPRESS, StudioCompressFocus.FILES, if (ar) "ضغط و ZIP وفك الأرشيف" else "Compress, ZIP & Unzip", if (ar) "ZIP / 7Z / PDF" else "ZIP / 7Z / PDF", VeloIcons.ArchiveZip, Color(0xFFD97706))
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Section(if (ar) "فيديو" else "Video", video, Color(0xFF1CB0F6), VeloIcons.Video, 0, onOpen)
        Section(if (ar) "صوت" else "Audio", audio, Color(0xFFA560E8), VeloIcons.Music, 3, onOpen)
        Section(if (ar) "صور" else "Images", image, Color(0xFF4BB800), VeloIcons.Image, 4, onOpen)
        Section(if (ar) "ملفات" else "Files", files, Color(0xFFD97706), VeloIcons.ArchiveZip, 6, onOpen)
    }
}

@Composable
private fun Section(
    title: String,
    tiles: List<Tile>,
    accent: Color,
    sectionIcon: ImageVector,
    staggerStart: Int,
    onOpen: (StudioToolTab, StudioCompressFocus) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VeloSectionIconBadge(
                icon = sectionIcon,
                color = accent,
                size = 28.dp,
                iconSize = 15.dp,
                cornerRadius = 9.dp,
                idlePhaseSeed = title
            )
            Text(
                text = title,
                style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
                color = VeloDS.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        val singleRow = tiles.size == 1
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tiles.forEachIndexed { idx, tile ->
                val gradStart = lerp(tile.color, Color.White, 0.04f)
                val gradEnd = lerp(tile.color, Color.Black, 0.24f)
                VeloGradientTileCard(
                    title = tile.label,
                    subtitle = if (singleRow) tile.subtitle else null,
                    icon = tile.icon,
                    gradientStart = gradStart,
                    gradientEnd = gradEnd,
                    horizontal = singleRow,
                    idlePhaseMs = ((staggerStart + idx) * 260) % 1800,
                    onClick = { onOpen(tile.tab, tile.focus) },
                    modifier = Modifier
                        .weight(1f)
                        .veloStaggeredAppear(staggerStart + idx, VeloDS.reduceMotion)
                        .testTag("studio_tab_${tile.tab.name.lowercase()}_${tile.focus.name.lowercase()}")
                )
            }
        }
    }
}

