package com.mediaarchiver.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloProCrownBadge
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloIdleFloat
import com.mediaarchiver.ui.designsystem.veloLipColor
import com.mediaarchiver.ui.designsystem.veloPressScale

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

/** 3D floating icon badge with bottom lip and gentle permanent idle float. */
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
    val gradStart = lerp(color, Color.Black, 0.14f)
    val gradEnd = lerp(color, Color.White, 0.14f)
    val lipHeight = 3.dp
    val phaseMs = remember(idlePhaseSeed) { (idlePhaseSeed.hashCode() and 0x7fffffff) % 1800 }
    Box(
        modifier = modifier
            .veloIdleFloat(amplitudeDp = 1.4f, periodMs = 3200, phaseMs = phaseMs)
            .size(width = size, height = size + lipHeight)
            .clip(RoundedCornerShape(cornerRadius + 1.dp))
            .background(veloLipColor(color, isDark = false))
            .padding(bottom = lipHeight),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(Brush.linearGradient(listOf(gradStart, gradEnd))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/** Unified 3D Mimo/Duolingo icon button keeping a full 48dp accessible touch target. */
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
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val lipHeight = if (enabled) 2.5.dp else 0.dp
    val offsetY by animateDpAsState(
        targetValue = if (pressed && enabled && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "studio_icon_btn_y"
    )
    val baseAccent = accentColor ?: colors.textSecondary
    val faceColor = when {
        !enabled -> colors.surfaceLow
        tintedFilled -> baseAccent
        else -> colors.surface
    }
    val lipColor = when {
        !enabled -> Color.Transparent
        tintedFilled -> veloLipColor(baseAccent, isDark = false)
        colors.isDark -> lerp(colors.hairline, Color.Black, 0.35f)
        else -> lerp(colors.hairline, Color(0xFF94A3B8), 0.35f)
    }
    val borderColor = when {
        !enabled -> colors.hairline.copy(alpha = 0.5f)
        tintedFilled -> veloLipColor(baseAccent, isDark = false).copy(alpha = 0.25f)
        accentColor != null -> accentColor.copy(alpha = if (colors.isDark) 0.52f else 0.38f)
        else -> colors.hairline
    }
    val iconTint = when {
        !enabled -> colors.textMuted
        tintedFilled -> Color.White
        accentColor != null -> accentColor
        else -> colors.textPrimary
    }
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .size(48.dp)
            .semantics { this.contentDescription = contentDescription }
            .veloPressScale(source, enabled = enabled, pressedScale = 0.93f)
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = visualSize, height = visualSize + lipHeight)
                .clip(shape)
                .background(lipColor)
                .padding(bottom = lipHeight),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(visualSize)
                    .offset(y = offsetY)
                    .clip(shape)
                    .background(faceColor)
                    .border(1.5.dp, borderColor, shape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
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
    val icon: ImageVector,
    val color: Color
)

@Composable
internal fun StudioHome(
    ar: Boolean,
    onOpen: (StudioToolTab, StudioCompressFocus) -> Unit
) {
    val video = listOf(
        Tile(StudioToolTab.CONVERT, StudioCompressFocus.FILES, if (ar) "تحويل" else "Convert", VeloIcons.Convert, Color(0xFF1CB0F6)),
        Tile(StudioToolTab.TRIM, StudioCompressFocus.FILES, if (ar) "قص" else "Trim", VeloIcons.Clip, Color(0xFFF97316)),
        Tile(StudioToolTab.SUBTITLES, StudioCompressFocus.FILES, if (ar) "ترجمة" else "Subtitles", VeloIcons.Subtitles, Color(0xFF06B6D4))
    )
    val audio = listOf(
        Tile(StudioToolTab.AUDIO, StudioCompressFocus.FILES, if (ar) "استخراج وتحويل الصوت" else "Extract & convert audio", VeloIcons.Music, Color(0xFFA560E8))
    )
    val image = listOf(
        Tile(StudioToolTab.GIF, StudioCompressFocus.FILES, if (ar) "صنع GIF" else "Make GIF", VeloIcons.Gif, Color(0xFF58CC02)),
        Tile(StudioToolTab.COMPRESS, StudioCompressFocus.IMAGE, if (ar) "تصغير الصور" else "Shrink images", VeloIcons.ShrinkImage, Color(0xFF58A700))
    )
    val files = listOf(
        Tile(StudioToolTab.COMPRESS, StudioCompressFocus.FILES, if (ar) "ضغط و ZIP وفك الأرشيف" else "Compress, ZIP & Unzip", VeloIcons.ArchiveZip, Color(0xFFE08600))
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section(if (ar) "فيديو" else "Video", video, Color(0xFF1CB0F6), onOpen)
        Section(if (ar) "صوت" else "Audio", audio, Color(0xFFA560E8), onOpen)
        Section(if (ar) "صور" else "Images", image, Color(0xFF58A700), onOpen)
        Section(if (ar) "ملفات" else "Files", files, Color(0xFFE08600), onOpen)
    }
}

@Composable
private fun Section(
    title: String,
    tiles: List<Tile>,
    accent: Color,
    onOpen: (StudioToolTab, StudioCompressFocus) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 6.dp, height = 18.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(accent)
            )
            Text(
                text = title,
                style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
                color = VeloDS.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tiles.forEach { tile ->
                ToolTile(
                    tile = tile,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpen(tile.tab, tile.focus) }
                )
            }
        }
    }
}

@Composable
private fun ToolTile(tile: Tile, modifier: Modifier, onClick: () -> Unit) {
    val colors = VeloDS.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduce = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val lipHeight = 3.5.dp
    val offsetY by animateDpAsState(
        targetValue = if (pressed && !reduce) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduce),
        label = "studio_tile_y"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduce) 0.96f else 1f,
        animationSpec = VeloMotion.bouncySpring(reduce),
        label = "studio_tile_scale"
    )
    val shape = RoundedCornerShape(18.dp)
    val lipColor = veloLipColor(tile.color, isDark = colors.isDark)
        .copy(alpha = if (colors.isDark) 0.72f else 0.45f)

    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(lipColor)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                onClick()
            }
            .padding(bottom = lipHeight)
            .testTag("studio_tab_${tile.tab.name.lowercase()}_${tile.focus.name.lowercase()}"),
        propagateMinConstraints = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = offsetY)
                .clip(shape)
                .background(colors.surface)
                .border(1.5.dp, tile.color.copy(alpha = if (colors.isDark) 0.55f else 0.42f), shape)
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioIconBadge(
                icon = tile.icon,
                color = tile.color,
                size = 42.dp,
                iconSize = 22.dp,
                cornerRadius = 12.dp,
                idlePhaseSeed = tile.label
            )
            Text(
                text = tile.label,
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
