package com.mediaarchiver.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.studio.MediaConversionStudio
import com.mediaarchiver.studio.StudioConversionPreset
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDropdownField
import com.mediaarchiver.ui.designsystem.VeloDropdownOption
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloProCrownBadge
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSlider
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloLipColor
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import kotlinx.coroutines.launch

enum class StudioToolTab(
    val titleAr: String,
    val titleEn: String,
    val icon: ImageVector
) {
    CONVERT("تحويل", "Convert", VeloIcons.Convert),
    TRIM("قص", "Trim", VeloIcons.Clip),
    COMPRESS("ضغط", "Compress", VeloIcons.Speed),
    AUDIO("صوت", "Audio", VeloIcons.Music),
    SUBTITLES("ترجمة", "Subtitles", VeloIcons.Subtitles),
    GIF("GIF", "GIF", VeloIcons.Image)
}

@Composable
fun StudioScreen(
    isProActive: Boolean,
    initialTab: StudioToolTab = StudioToolTab.CONVERT,
    onOpenPaywall: () -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val toolsPalette = VeloDS.sections.tools
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"

    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedName by remember { mutableStateOf("") }
    var pickedDurationMs by remember { mutableLongStateOf(0L) }

    var convertPreset by remember { mutableStateOf(StudioConversionPreset.CONVERT_MP4) }
    var compressPreset by remember { mutableStateOf(StudioConversionPreset.COMPRESS_720P) }
    var audioPreset by remember { mutableStateOf(StudioConversionPreset.AUDIO_AAC) }
    var subtitleToVtt by remember { mutableStateOf(true) }

    var trimStartSec by remember { mutableFloatStateOf(0f) }
    var trimEndSec by remember { mutableFloatStateOf(15f) }
    var gifStartSec by remember { mutableFloatStateOf(0f) }
    var gifDurationSec by remember { mutableFloatStateOf(4f) }
    var gifFps by remember { mutableIntStateOf(6) }
    var gifWidth by remember { mutableIntStateOf(320) }

    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var lastSavedPath by remember { mutableStateOf<String?>(null) }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pickedUri = uri
            pickedName = queryStudioFileName(context, uri) ?: "velo_media"
            lastSavedPath = null
        }
    }

    LaunchedEffect(pickedUri, selectedTab) {
        val u = pickedUri
        if (u != null && selectedTab != StudioToolTab.SUBTITLES) {
            val dur = MediaConversionStudio.probeDurationMs(context, u)
            pickedDurationMs = dur
            if (dur > 0L) {
                val durSec = (dur / 1000f).coerceAtLeast(1f)
                trimStartSec = 0f
                trimEndSec = durSec.coerceAtMost(30f)
                gifStartSec = 0f
                gifDurationSec = durSec.coerceAtMost(4f)
            }
        }
    }

    fun requireProOrRun(action: () -> Unit) {
        if (!isProActive) {
            onOpenPaywall()
        } else {
            action()
        }
    }

    fun pickForTab() {
        val mimes = when (selectedTab) {
            StudioToolTab.SUBTITLES -> arrayOf("text/*", "application/x-subrip", "application/octet-stream")
            else -> arrayOf("video/*", "audio/*")
        }
        mediaPicker.launch(mimes)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            // Standalone Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("studio_back_button")
                    ) {
                        Icon(
                            imageVector = VeloIcons.Back,
                            contentDescription = str(R.string.onboarding_back),
                            tint = colors.textPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(toolsPalette.gradient()),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = VeloIcons.Convert,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isArabic) "استوديو Velo" else "Velo Studio",
                                style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                maxLines = 1
                            )
                            if (!isProActive) {
                                VeloProCrownBadge(size = 20.dp)
                            }
                        }
                        Text(
                            text = if (isArabic) "تحويل وقص وضغط وصوت وترجمة و GIF محلياً" else "Local convert, trim, compress, audio, subs & GIF",
                            style = VeloDS.type.caption,
                            color = colors.textSecondary,
                            maxLines = 2
                        )
                    }
                }
            }

            // Clean Non-Scrolling 2x3 Tab Grid (Zero horizontal scroll!)
            val rows = StudioToolTab.entries.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { rowTabs ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowTabs.forEach { tab ->
                            StudioTabTile(
                                tab = tab,
                                selected = selectedTab == tab,
                                isArabic = isArabic,
                                accentColor = toolsPalette.primary,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    selectedTab = tab
                                    lastSavedPath = null
                                }
                            )
                        }
                    }
                }
            }

            // Source File Picker Card
            VeloBentoCard(
                tone = VeloCardTone.Default,
                contentPadding = PaddingValues(VeloSpacing.md),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isArabic) "الملف المصدر" else "Source file",
                        style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    if (pickedUri != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(VeloRadii.md))
                                .background(colors.surfaceLow)
                                .border(1.dp, toolsPalette.primary.copy(alpha = 0.45f), RoundedCornerShape(VeloRadii.md))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = selectedTab.icon,
                                contentDescription = null,
                                tint = toolsPalette.primary
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = pickedName,
                                    style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (pickedDurationMs > 0L) {
                                    Text(
                                        text = formatTime((pickedDurationMs / 1000L).toInt()),
                                        style = VeloDS.type.monoTabular,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                    VeloButton(
                        text = if (pickedUri == null) {
                            if (isArabic) "اختر ملفاً من الجهاز" else "Choose a file from device"
                        } else {
                            if (isArabic) "تغيير الملف" else "Change file"
                        },
                        leadingIcon = VeloIcons.Folder,
                        variant = VeloButtonVariant.Secondary,
                        accentColor = toolsPalette.primary,
                        fillWidth = true,
                        enabled = !running,
                        onClick = ::pickForTab,
                        modifier = Modifier.testTag("studio_pick_file_button")
                    )
                }
            }

            // Tab-specific controls
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(VeloMotion.shortTween(reduceMotion)) togetherWith
                        fadeOut(VeloMotion.shortTween(reduceMotion))
                },
                label = "studio_tab_content"
            ) { tab ->
                VeloBentoCard(
                    tone = VeloCardTone.Elevated,
                    contentPadding = PaddingValues(VeloSpacing.md),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (tab) {
                            StudioToolTab.CONVERT -> {
                                Text(
                                    text = if (isArabic) "تحويل وتعديل الفيديو" else "Convert & Transform",
                                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                                VeloDropdownField(
                                    label = if (isArabic) "صيغة التحويل" else "Conversion preset",
                                    selected = convertPreset,
                                    options = listOf(
                                        VeloDropdownOption(StudioConversionPreset.CONVERT_MP4, if (isArabic) "MP4 قياسي (H.264)" else "Standard H.264 MP4"),
                                        VeloDropdownOption(StudioConversionPreset.ROTATE_90, if (isArabic) "تدوير الفيديو 90°" else "Rotate 90° Clockwise"),
                                        VeloDropdownOption(StudioConversionPreset.MUTE_VIDEO, if (isArabic) "إزالة الصوت من الفيديو" else "Remove Audio Track")
                                    ),
                                    onSelect = { convertPreset = it },
                                    accentColor = toolsPalette.primary
                                )
                            }

                            StudioToolTab.TRIM -> {
                                val maxDur = (pickedDurationMs / 1000f).coerceAtLeast(30f)
                                Text(
                                    text = if (isArabic) "قص مقطع من الفيديو" else "Trim Video Clip",
                                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (isArabic) "بداية القص: ${formatTime(trimStartSec.toInt())}" else "Start: ${formatTime(trimStartSec.toInt())}",
                                        style = VeloDS.type.monoTabular,
                                        color = colors.textSecondary
                                    )
                                    VeloSlider(
                                        value = trimStartSec.coerceIn(0f, maxDur),
                                        onValueChange = {
                                            trimStartSec = it
                                            if (trimEndSec <= it + 1f) trimEndSec = (it + 2f).coerceAtMost(maxDur)
                                        },
                                        valueRange = 0f..maxDur
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (isArabic) "نهاية القص: ${formatTime(trimEndSec.toInt())}" else "End: ${formatTime(trimEndSec.toInt())}",
                                        style = VeloDS.type.monoTabular,
                                        color = colors.textSecondary
                                    )
                                    VeloSlider(
                                        value = trimEndSec.coerceIn(1f, maxDur),
                                        onValueChange = {
                                            trimEndSec = it.coerceAtLeast(trimStartSec + 1f)
                                        },
                                        valueRange = 1f..maxDur
                                    )
                                }
                            }

                            StudioToolTab.COMPRESS -> {
                                Text(
                                    text = if (isArabic) "ضغط حجم الفيديو" else "Compress Video Size",
                                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                                VeloDropdownField(
                                    label = if (isArabic) "مستوى الضغط" else "Compression profile",
                                    selected = compressPreset,
                                    options = listOf(
                                        VeloDropdownOption(StudioConversionPreset.COMPRESS_720P, if (isArabic) "متوازن 720p (جودة عالية)" else "Balanced 720p (High quality)"),
                                        VeloDropdownOption(StudioConversionPreset.COMPRESS_480P, if (isArabic) "اقتصادي 480p (أصغر حجم)" else "Compact 480p (Smallest size)")
                                    ),
                                    onSelect = { compressPreset = it },
                                    accentColor = toolsPalette.primary
                                )
                            }

                            StudioToolTab.AUDIO -> {
                                Text(
                                    text = if (isArabic) "أدوات الصوت" else "Audio Tools",
                                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                                VeloDropdownField(
                                    label = if (isArabic) "العملية الصوتية" else "Audio operation",
                                    selected = audioPreset,
                                    options = listOf(
                                        VeloDropdownOption(StudioConversionPreset.AUDIO_AAC, if (isArabic) "استخراج الصوت (M4A AAC)" else "Extract Audio (M4A AAC)"),
                                        VeloDropdownOption(StudioConversionPreset.MUTE_VIDEO, if (isArabic) "كتم الفيديو وإزالة الصوت" else "Mute Video (Remove audio)")
                                    ),
                                    onSelect = { audioPreset = it },
                                    accentColor = toolsPalette.primary
                                )
                            }

                            StudioToolTab.SUBTITLES -> {
                                Text(
                                    text = if (isArabic) "تحويل ملفات الترجمة (SRT / VTT)" else "Subtitle Converter (SRT / VTT)",
                                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                                VeloDropdownField(
                                    label = if (isArabic) "صيغة الإخراج" else "Output format",
                                    selected = subtitleToVtt,
                                    options = listOf(
                                        VeloDropdownOption(true, if (isArabic) "تحويل إلى WebVTT (.vtt)" else "Convert to WebVTT (.vtt)"),
                                        VeloDropdownOption(false, if (isArabic) "تحويل إلى SubRip (.srt)" else "Convert to SubRip (.srt)")
                                    ),
                                    onSelect = { subtitleToVtt = it },
                                    accentColor = toolsPalette.primary
                                )
                            }

                            StudioToolTab.GIF -> {
                                val maxStart = (pickedDurationMs / 1000f).coerceAtLeast(20f)
                                Text(
                                    text = if (isArabic) "صانع صور GIF المتحركة" else "Animated GIF Maker",
                                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (isArabic) "البداية: ${formatTime(gifStartSec.toInt())}" else "Start: ${formatTime(gifStartSec.toInt())}",
                                        style = VeloDS.type.monoTabular,
                                        color = colors.textSecondary
                                    )
                                    VeloSlider(
                                        value = gifStartSec.coerceIn(0f, maxStart),
                                        onValueChange = { gifStartSec = it },
                                        valueRange = 0f..maxStart
                                    )
                                }
                                VeloDropdownField(
                                    label = if (isArabic) "المدة" else "Duration",
                                    selected = gifDurationSec.toInt().coerceIn(2, 8),
                                    options = listOf(2, 4, 6, 8).map { s ->
                                        VeloDropdownOption(s, if (isArabic) "$s ثوانٍ" else "$s seconds")
                                    },
                                    onSelect = { gifDurationSec = it.toFloat() },
                                    accentColor = toolsPalette.primary
                                )
                                VeloDropdownField(
                                    label = if (isArabic) "الدقة والإطارات" else "Quality & FPS",
                                    selected = Pair(gifWidth, gifFps),
                                    options = listOf(
                                        VeloDropdownOption(Pair(240, 5), if (isArabic) "خفيف (240px • 5fps)" else "Light (240px • 5fps)"),
                                        VeloDropdownOption(Pair(320, 6), if (isArabic) "متوازن (320px • 6fps)" else "Balanced (320px • 6fps)"),
                                        VeloDropdownOption(Pair(400, 8), if (isArabic) "عالي (400px • 8fps)" else "Crisp (400px • 8fps)")
                                    ),
                                    onSelect = {
                                        gifWidth = it.first
                                        gifFps = it.second
                                    },
                                    accentColor = toolsPalette.primary
                                )
                            }
                        }

                        if (running) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                VeloLinearProgress(progress = progress, height = 8.dp)
                                Text(
                                    text = "${(progress * 100).toInt()}%",
                                    style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                                    color = toolsPalette.primary
                                )
                            }
                        }

                        lastSavedPath?.let { path ->
                            Text(
                                text = if (isArabic) "تم الحفظ في: $path" else "Saved to: $path",
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = VeloDS.states.success
                            )
                        }

                        VeloButton(
                            text = when {
                                running -> if (isArabic) "جاري المعالجة..." else "Processing..."
                                !isProActive -> if (isArabic) "فتح عبر Velo Premium" else "Unlock with Velo Premium"
                                else -> if (isArabic) "بدء المعالجة الآن" else "Start Processing"
                            },
                            leadingIcon = if (!isProActive) VeloIcons.Premium else VeloIcons.Bolt,
                            variant = VeloButtonVariant.Primary,
                            accentColor = if (!isProActive) VeloDS.sections.premium.primary else toolsPalette.primary,
                            fillWidth = true,
                            enabled = !running && (pickedUri != null || !isProActive),
                            onClick = {
                                requireProOrRun {
                                    val uri = pickedUri ?: run {
                                        onShowMessage(if (isArabic) "اختر ملفاً أولاً" else "Pick a file first")
                                        return@requireProOrRun
                                    }
                                    running = true
                                    progress = 0f
                                    lastSavedPath = null
                                    scope.launch {
                                        val res = runCatching {
                                            when (tab) {
                                                StudioToolTab.CONVERT -> MediaConversionStudio.convertUri(
                                                    ctx = context,
                                                    inputUri = uri,
                                                    baseName = pickedName,
                                                    preset = convertPreset,
                                                    onProgress = { progress = it }
                                                )
                                                StudioToolTab.TRIM -> MediaConversionStudio.trimUri(
                                                    ctx = context,
                                                    inputUri = uri,
                                                    baseName = pickedName,
                                                    startMs = (trimStartSec * 1000f).toLong(),
                                                    endMs = (trimEndSec * 1000f).toLong(),
                                                    onProgress = { progress = it }
                                                )
                                                StudioToolTab.COMPRESS -> MediaConversionStudio.convertUri(
                                                    ctx = context,
                                                    inputUri = uri,
                                                    baseName = pickedName,
                                                    preset = compressPreset,
                                                    onProgress = { progress = it }
                                                )
                                                StudioToolTab.AUDIO -> MediaConversionStudio.convertUri(
                                                    ctx = context,
                                                    inputUri = uri,
                                                    baseName = pickedName,
                                                    preset = audioPreset,
                                                    onProgress = { progress = it }
                                                )
                                                StudioToolTab.SUBTITLES -> {
                                                    progress = 0.5f
                                                    val out = MediaConversionStudio.convertSubtitleFile(
                                                        ctx = context,
                                                        inputUri = uri,
                                                        baseName = pickedName,
                                                        toVtt = subtitleToVtt
                                                    )
                                                    progress = 1f
                                                    out
                                                }
                                                StudioToolTab.GIF -> MediaConversionStudio.exportAnimatedGif(
                                                    ctx = context,
                                                    inputUri = uri,
                                                    baseName = pickedName,
                                                    startMs = (gifStartSec * 1000f).toLong(),
                                                    durationMs = (gifDurationSec * 1000f).toLong(),
                                                    fps = gifFps,
                                                    maxWidth = gifWidth,
                                                    onProgress = { progress = it }
                                                )
                                            }
                                        }
                                        running = false
                                        res.onSuccess { saved ->
                                            lastSavedPath = saved.displayPath
                                            onShowMessage(
                                                if (isArabic) "اكتملت المعالجة وتم الحفظ!"
                                                else "Done! Saved to Converted folder."
                                            )
                                        }.onFailure { err ->
                                            onShowMessage(
                                                if (isArabic) "تعذرت المعالجة: ${err.localizedMessage ?: "صيغة غير مدعومة"}"
                                                else "Failed: ${err.localizedMessage ?: "Unsupported file"}"
                                            )
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.testTag("studio_run_button")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StudioTabTile(
    tab: StudioToolTab,
    selected: Boolean,
    isArabic: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressOffset by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) 2.5.dp else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "studio_tab_y"
    )
    val shape = RoundedCornerShape(16.dp)
    val lip = if (selected) veloLipColor(accentColor, colors.isDark) else colors.hairline
    val fg = if (selected) Color.White else colors.textPrimary

    Box(
        modifier = modifier
            .height(64.dp)
            .clip(shape)
            .background(lip)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                onClick()
            }
            .padding(bottom = 2.5.dp)
            .testTag("studio_tab_${tab.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .offset(y = pressOffset)
                .clip(shape)
                .background(if (selected) accentColor else colors.surface)
                .border(
                    width = if (selected) 0.dp else 1.5.dp,
                    color = if (selected) Color.Transparent else colors.hairline,
                    shape = shape
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {
            Icon(
                imageVector = tab.icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (isArabic) tab.titleAr else tab.titleEn,
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun queryStudioFileName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
