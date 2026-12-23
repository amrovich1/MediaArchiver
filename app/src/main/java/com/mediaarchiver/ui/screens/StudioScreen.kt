package com.mediaarchiver.ui.screens

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.studio.MediaConversionStudio
import com.mediaarchiver.studio.StudioConversionPreset
import com.mediaarchiver.studio.StudioExtras
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDropdownField
import com.mediaarchiver.ui.designsystem.VeloDropdownOption
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloIdleFloat
import com.mediaarchiver.ui.designsystem.veloLipColor
import com.mediaarchiver.ui.designsystem.veloPressScale
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import kotlinx.coroutines.launch

enum class StudioToolTab(
    val titleAr: String,
    val titleEn: String,
    val icon: ImageVector
) {
    CONVERT("تحويل", "Convert", VeloIcons.Convert),
    TRIM("قص", "Trim", VeloIcons.Clip),
    COMPRESS("ضغط", "Compress", VeloIcons.ArchiveZip),
    AUDIO("صوت", "Audio", VeloIcons.Music),
    SUBTITLES("ترجمة", "Subtitles", VeloIcons.Subtitles),
    GIF("GIF", "GIF", VeloIcons.Gif)
}

internal data class StudioPickedFile(
    val uri: Uri,
    val name: String,
    val mime: String,
    val sizeBytes: Long,
    val durationMs: Long = 0L
)

private fun pickedFileKindIcon(file: StudioPickedFile): Pair<ImageVector, Color> = when {
    StudioExtras.isVideoFile(file.name, file.mime) -> VeloIcons.Video to Color(0xFF1CB0F6)
    StudioExtras.isAudioFile(file.name, file.mime) -> VeloIcons.Audio to Color(0xFFA560E8)
    StudioExtras.isImageFile(file.name, file.mime) -> VeloIcons.Image to Color(0xFF58CC02)
    StudioExtras.isArchiveFile(file.name, file.mime) -> VeloIcons.ArchiveZip to Color(0xFFE08600)
    StudioExtras.isPdfFile(file.name, file.mime) -> VeloIcons.Notes to Color(0xFFE5484D)
    else -> VeloIcons.Folder to Color(0xFF6B7FD7)
}

@OptIn(ExperimentalLayoutApi::class)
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
    val haptics = rememberVeloHaptics()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"

    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    var compressFocus by rememberSaveable { mutableStateOf(StudioCompressFocus.FILES) }
    var toolOpen by rememberSaveable { mutableStateOf(initialTab != StudioToolTab.CONVERT) }

    var pickedFiles by remember { mutableStateOf<List<StudioPickedFile>>(emptyList()) }
    var activeFileIndex by remember { mutableIntStateOf(0) }

    var convertPreset by remember { mutableStateOf(StudioConversionPreset.CONVERT_MP4) }
    var trimStartSec by remember { mutableFloatStateOf(0f) }
    var trimEndSec by remember { mutableFloatStateOf(15f) }
    var gifStartSec by remember { mutableFloatStateOf(0f) }
    var gifDurationSec by remember { mutableFloatStateOf(4f) }
    var gifFps by remember { mutableIntStateOf(6) }
    var gifWidth by remember { mutableIntStateOf(360) }
    var gifColors by remember { mutableIntStateOf(256) }
    var showRangeEditor by remember { mutableStateOf(false) }

    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var batchLabel by remember { mutableStateOf("") }
    var lastSavedPath by remember { mutableStateOf<String?>(null) }

    val activeAccent = studioTabColor(selectedTab, compressFocus)
    val activeFile = pickedFiles.getOrNull(activeFileIndex.coerceIn(0, (pickedFiles.size - 1).coerceAtLeast(0)))
    val pickedDurationMs = activeFile?.durationMs ?: 0L

    fun resetSelection() {
        pickedFiles = emptyList()
        activeFileIndex = 0
        trimStartSec = 0f
        trimEndSec = 15f
        gifStartSec = 0f
        gifDurationSec = 4f
        showRangeEditor = false
        progress = 0f
        batchLabel = ""
        lastSavedPath = null
    }

    fun selectTool(tab: StudioToolTab, focus: StudioCompressFocus = StudioCompressFocus.FILES) {
        if (running) return
        selectedTab = tab
        compressFocus = focus
        resetSelection()
        toolOpen = true
    }

    fun goHome() {
        if (running) return
        resetSelection()
        toolOpen = false
    }

    BackHandler(enabled = toolOpen) { goHome() }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val existingUris = pickedFiles.map { it.uri.toString() }.toHashSet()
            val added = uris.mapNotNull { uri ->
                if (!existingUris.add(uri.toString())) return@mapNotNull null
                val name = StudioExtras.displayName(context, uri)
                val rawMime = context.contentResolver.getType(uri).orEmpty()
                val mime = if (rawMime.isBlank() || rawMime == "application/octet-stream") {
                    StudioExtras.mimeForName(name)
                } else rawMime
                val sizeBytes = StudioExtras.fileSize(context, uri)
                StudioPickedFile(uri = uri, name = name, mime = mime, sizeBytes = sizeBytes)
            }
            if (added.isNotEmpty()) {
                pickedFiles = pickedFiles + added
                if (activeFileIndex !in pickedFiles.indices) activeFileIndex = 0
                lastSavedPath = null
            }
        }
    }

    // Probe duration for the active file on single-clip tools (Trim / GIF)
    LaunchedEffect(activeFile?.uri, selectedTab) {
        val current = activeFile ?: return@LaunchedEffect
        if (selectedTab != StudioToolTab.SUBTITLES && selectedTab != StudioToolTab.COMPRESS) {
            if (current.durationMs == 0L && (StudioExtras.isVideoFile(current.name, current.mime) || StudioExtras.isAudioFile(current.name, current.mime))) {
                val dur = MediaConversionStudio.probeDurationMs(context, current.uri)
                if (dur > 0L) {
                    pickedFiles = pickedFiles.map {
                        if (it.uri == current.uri) it.copy(durationMs = dur) else it
                    }
                    val durSec = (dur / 1000f).coerceAtLeast(1f)
                    trimStartSec = 0f
                    trimEndSec = durSec
                    gifStartSec = 0f
                    gifDurationSec = durSec.coerceAtMost(4f)
                }
            } else if (current.durationMs > 0L) {
                val durSec = (current.durationMs / 1000f).coerceAtLeast(1f)
                trimStartSec = 0f
                trimEndSec = durSec
                gifStartSec = 0f
                gifDurationSec = durSec.coerceAtMost(4f)
            }
        }
    }

    val editorFile = activeFile
    if (showRangeEditor && editorFile != null && editorFile.durationMs > 0L) {
        val isGif = selectedTab == StudioToolTab.GIF
        RangeEditorDialog(
            uri = editorFile.uri,
            durationSec = editorFile.durationMs / 1000f,
            isGif = isGif,
            initial = if (isGif) {
                RangeChoice(gifStartSec, gifStartSec + gifDurationSec, gifFps, gifWidth, gifColors)
            } else {
                RangeChoice(trimStartSec, trimEndSec, gifFps, gifWidth, gifColors)
            },
            isArabic = isArabic,
            onClose = { showRangeEditor = false },
            onDone = { choice ->
                if (isGif) {
                    gifStartSec = choice.start
                    gifDurationSec = choice.end - choice.start
                    gifFps = choice.fps
                    gifWidth = choice.width
                    gifColors = choice.colors
                } else {
                    trimStartSec = choice.start
                    trimEndSec = choice.end
                }
                showRangeEditor = false
            }
        )
    }

    fun requireProOrRun(action: () -> Unit) {
        if (!isProActive) onOpenPaywall() else action()
    }

    fun pickForTab() {
        val mimes = when {
            selectedTab == StudioToolTab.COMPRESS && compressFocus == StudioCompressFocus.IMAGE -> arrayOf("image/*")
            selectedTab == StudioToolTab.COMPRESS -> arrayOf("*/*")
            selectedTab == StudioToolTab.TRIM || selectedTab == StudioToolTab.GIF -> arrayOf("video/*")
            else -> arrayOf("video/*", "audio/*")
        }
        mediaPicker.launch(mimes)
    }

    val supportsMultiBatch = selectedTab == StudioToolTab.CONVERT ||
        selectedTab == StudioToolTab.AUDIO ||
        selectedTab == StudioToolTab.COMPRESS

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
            if (!toolOpen) {
                StudioHeader(
                    title = if (isArabic) "استوديو Velo" else "Velo Studio",
                    hint = if (isArabic) "كل الأدوات تعمل على موبايلك" else "Every tool runs on your phone",
                    showCrown = !isProActive,
                    onBack = onBack,
                    accentColor = Color(0xFF1CB0F6),
                    icon = VeloIcons.Convert,
                    backContentDescription = if (isArabic) "رجوع" else "Back"
                )
                StudioHome(isArabic) { tab, focus -> selectTool(tab, focus) }
            } else {
                StudioHeader(
                    title = studioToolTitle(selectedTab, compressFocus, isArabic),
                    hint = studioHint(selectedTab, isArabic, compressFocus),
                    showCrown = !isProActive,
                    onBack = ::goHome,
                    accentColor = activeAccent,
                    icon = studioToolIcon(selectedTab, compressFocus),
                    backContentDescription = if (isArabic) "رجوع إلى الاستوديو" else "Back to Studio"
                )

                // Non-scrolling 2x3 Mimo/Duolingo 3D tool tabs (resets selection on switch)
                StudioToolTabsGrid(
                    selectedTab = selectedTab,
                    compressFocus = compressFocus,
                    isArabic = isArabic,
                    enabled = !running,
                    onSelect = { tab ->
                        val nextFocus = if (tab == StudioToolTab.COMPRESS) StudioCompressFocus.FILES else compressFocus
                        if (tab != selectedTab || (tab == StudioToolTab.COMPRESS && nextFocus != compressFocus)) {
                            selectTool(tab, nextFocus)
                        }
                    }
                )

                // Source File Picker Card with multi-file list & X clear buttons
                VeloBentoCard(
                    tone = VeloCardTone.Default,
                    contentPadding = PaddingValues(VeloSpacing.md),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when {
                                    pickedFiles.size > 1 -> if (isArabic) "الملفات المختارة (${pickedFiles.size})" else "Selected files (${pickedFiles.size})"
                                    pickedFiles.size == 1 -> if (isArabic) "الملف المصدر" else "Source file"
                                    supportsMultiBatch -> if (isArabic) "الملفات المصدر (واحد أو أكثر)" else "Source files (one or more)"
                                    else -> if (isArabic) "الملف المصدر" else "Source file"
                                },
                                style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.45.em),
                                color = colors.textPrimary,
                                maxLines = 2,
                                modifier = Modifier.weight(1f)
                            )
                            if (pickedFiles.size > 1 && !running) {
                                VeloButton(
                                    text = if (isArabic) "مسح الكل" else "Clear all",
                                    leadingIcon = VeloIcons.DeleteSweep,
                                    variant = VeloButtonVariant.Destructive,
                                    compact = true,
                                    onClick = ::resetSelection,
                                    modifier = Modifier.testTag("studio_clear_all_files_button")
                                )
                            }
                        }

                        if (pickedFiles.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                pickedFiles.forEachIndexed { idx, file ->
                                    val (kindIcon, kindColor) = pickedFileKindIcon(file)
                                    val isCurrent = !supportsMultiBatch && idx == activeFileIndex
                                    val sizeLabel = if (file.sizeBytes > 0L) Formatter.formatShortFileSize(context, file.sizeBytes) else ""
                                    val durLabel = if (file.durationMs > 0L) formatTime((file.durationMs / 1000L).toInt()) else ""
                                    val meta = listOf(sizeLabel, durLabel).filter { it.isNotBlank() }.joinToString(" · ")
                                    val rowShape = RoundedCornerShape(VeloRadii.md)
                                    val rowLip = if (isCurrent) veloLipColor(kindColor, colors.isDark).copy(alpha = 0.7f)
                                    else kindColor.copy(alpha = if (colors.isDark) 0.30f else 0.22f)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(rowShape)
                                            .background(rowLip)
                                            .padding(bottom = 2.5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(rowShape)
                                                .background(if (isCurrent) kindColor.copy(alpha = 0.16f) else colors.surface)
                                                .border(
                                                    width = 1.5.dp,
                                                    color = if (isCurrent) kindColor else kindColor.copy(alpha = 0.38f),
                                                    shape = rowShape
                                                )
                                                .clickable(enabled = !supportsMultiBatch && !running) {
                                                    haptics.tick()
                                                    activeFileIndex = idx
                                                    lastSavedPath = null
                                                }
                                                .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            StudioIconBadge(
                                                icon = kindIcon,
                                                color = kindColor,
                                                size = 34.dp,
                                                iconSize = 18.dp,
                                                cornerRadius = 10.dp,
                                                idlePhaseSeed = file.name
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = file.name,
                                                    style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold, lineHeight = 1.4.em),
                                                    color = colors.textPrimary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (meta.isNotBlank()) {
                                                    Text(
                                                        text = meta,
                                                        style = VeloDS.type.caption.copy(lineHeight = 1.35.em),
                                                        color = colors.textSecondary,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            StudioIconButton(
                                                icon = VeloIcons.Close,
                                                contentDescription = if (isArabic) "إزالة ${file.name}" else "Remove ${file.name}",
                                                enabled = !running,
                                                accentColor = colors.danger,
                                                visualSize = 32.dp,
                                                iconSize = 17.dp,
                                                onClick = {
                                                    haptics.destructive()
                                                    val updated = pickedFiles.filterIndexed { i, _ -> i != idx }
                                                    pickedFiles = updated
                                                    lastSavedPath = null
                                                    if (updated.isEmpty()) {
                                                        resetSelection()
                                                    } else {
                                                        activeFileIndex = activeFileIndex.coerceIn(0, updated.lastIndex)
                                                    }
                                                },
                                                modifier = Modifier.testTag(
                                                    if (idx == 0) "studio_clear_file_button" else "studio_clear_file_$idx"
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!supportsMultiBatch && pickedFiles.size > 1) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (isArabic) "اختر الملف النشط للمعاينة:" else "Active file for preview:",
                                    style = VeloDS.type.caption.copy(lineHeight = 1.4.em),
                                    color = colors.textSecondary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    pickedFiles.forEachIndexed { idx, file ->
                                        val shortName = if (file.name.length > 18) file.name.take(15) + "…" else file.name
                                        VeloChip(
                                            label = shortName,
                                            selected = idx == activeFileIndex,
                                            accentColor = activeAccent,
                                            onClick = {
                                                activeFileIndex = idx
                                                lastSavedPath = null
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        VeloButton(
                            text = when {
                                pickedFiles.isEmpty() && supportsMultiBatch ->
                                    if (isArabic) "اختر ملفاً أو عدة ملفات" else "Choose file or multiple files"
                                pickedFiles.isEmpty() ->
                                    if (isArabic) "اختر ملفاً من الجهاز" else "Choose a file from device"
                                else ->
                                    if (isArabic) "إضافة ملفات أخرى" else "Add more files"
                            },
                            leadingIcon = VeloIcons.Folder,
                            variant = VeloButtonVariant.Secondary,
                            accentColor = activeAccent,
                            fillWidth = true,
                            enabled = !running,
                            onClick = ::pickForTab,
                            modifier = Modifier.testTag("studio_pick_file_button")
                        )
                    }
                }

                // Tab-specific controls — keyed by tab, toolOpen, and compressFocus so NO local state persists across tools
                AnimatedContent(
                    targetState = Triple(selectedTab, toolOpen, compressFocus),
                    transitionSpec = {
                        VeloMotion.tabContentTransition(reduceMotion, isRtl)
                    },
                    label = "studio_tab_content"
                ) { (tab, open, focus) ->
                    key(tab, open, focus) {
                        val accent = studioTabColor(tab, focus)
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
                                            style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.45.em),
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
                                            accentColor = accent
                                        )
                                    }

                                    StudioToolTab.TRIM -> RangeSummary(
                                        ar = isArabic,
                                        start = trimStartSec,
                                        end = trimEndSec,
                                        enabled = activeFile != null,
                                        accentColor = accent,
                                        onEdit = {
                                            if (pickedDurationMs > 0L) {
                                                showRangeEditor = true
                                            } else {
                                                onShowMessage(if (isArabic) "لم يتم قراءة مدة الفيديو بعد" else "Video duration isn't ready yet")
                                            }
                                        }
                                    )

                                    StudioToolTab.COMPRESS -> StudioPanel(
                                        audio = false,
                                        files = pickedFiles,
                                        ar = isArabic,
                                        gate = { requireProOrRun(it) },
                                        onMessage = onShowMessage,
                                        compressFocus = focus
                                    )

                                    StudioToolTab.AUDIO -> StudioPanel(
                                        audio = true,
                                        files = pickedFiles,
                                        ar = isArabic,
                                        gate = { requireProOrRun(it) },
                                        onMessage = onShowMessage
                                    )

                                    StudioToolTab.SUBTITLES -> SubtitlePanel(
                                        file = activeFile,
                                        ar = isArabic,
                                        gate = { requireProOrRun(it) },
                                        onMessage = onShowMessage
                                    )

                                    StudioToolTab.GIF -> RangeSummary(
                                        ar = isArabic,
                                        start = gifStartSec,
                                        end = gifStartSec + gifDurationSec,
                                        enabled = activeFile != null,
                                        accentColor = accent,
                                        onEdit = {
                                            if (pickedDurationMs > 0L) {
                                                showRangeEditor = true
                                            } else {
                                                onShowMessage(if (isArabic) "لم يتم قراءة مدة الفيديو بعد" else "Video duration isn't ready yet")
                                            }
                                        }
                                    )
                                }

                                if (running) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        VeloLinearProgress(progress = progress, height = 8.dp)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = batchLabel.ifBlank { if (isArabic) "جاري المعالجة..." else "Processing..." },
                                                style = VeloDS.type.caption.copy(lineHeight = 1.4.em),
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = "${(progress * 100).toInt()}%",
                                                style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                                                color = accent
                                            )
                                        }
                                    }
                                }

                                lastSavedPath?.let { path ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(veloLipColor(VeloDS.states.success, colors.isDark).copy(alpha = 0.65f))
                                            .padding(bottom = 2.5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(VeloDS.states.success.copy(alpha = 0.14f))
                                                .border(1.5.dp, VeloDS.states.success.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            StudioIconBadge(
                                                icon = VeloIcons.Check,
                                                color = VeloDS.states.success,
                                                size = 30.dp,
                                                iconSize = 16.dp,
                                                cornerRadius = 9.dp,
                                                idlePhaseSeed = "saved_ok"
                                            )
                                            Text(
                                                text = if (isArabic) "تم الحفظ في: $path" else "Saved to: $path",
                                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold, lineHeight = 1.45.em),
                                                color = VeloDS.states.success,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                if (tab != StudioToolTab.COMPRESS && tab != StudioToolTab.AUDIO && tab != StudioToolTab.SUBTITLES) {
                                    VeloButton(
                                        text = when {
                                            running -> if (isArabic) "جاري المعالجة..." else "Processing..."
                                            !isProActive -> if (isArabic) "فتح عبر Velo Premium" else "Unlock with Velo Premium"
                                            tab == StudioToolTab.CONVERT && pickedFiles.size > 1 ->
                                                if (isArabic) "تحويل ${pickedFiles.size} ملفات الآن" else "Convert ${pickedFiles.size} files"
                                            else -> if (isArabic) "بدء المعالجة الآن" else "Start Processing"
                                        },
                                        leadingIcon = if (!isProActive) VeloIcons.Premium else VeloIcons.Bolt,
                                        variant = VeloButtonVariant.Primary,
                                        accentColor = if (!isProActive) VeloDS.sections.premium.primary else accent,
                                        fillWidth = true,
                                        enabled = !running && (pickedFiles.isNotEmpty() || !isProActive),
                                        onClick = {
                                            requireProOrRun {
                                                val targetFiles = pickedFiles
                                                val single = activeFile
                                                if (targetFiles.isEmpty() || single == null) {
                                                    onShowMessage(if (isArabic) "اختر ملفاً أولاً" else "Pick a file first")
                                                    return@requireProOrRun
                                                }
                                                running = true
                                                progress = 0f
                                                batchLabel = ""
                                                lastSavedPath = null
                                                scope.launch {
                                                    if (tab == StudioToolTab.CONVERT) {
                                                        var okCount = 0
                                                        var failCount = 0
                                                        var lastPath = ""
                                                        targetFiles.forEachIndexed { idx, file ->
                                                            batchLabel = "${idx + 1}/${targetFiles.size} · ${file.name}"
                                                            val res = runCatching {
                                                                MediaConversionStudio.convertUri(
                                                                    ctx = context,
                                                                    inputUri = file.uri,
                                                                    baseName = file.name,
                                                                    preset = convertPreset,
                                                                    onProgress = { p ->
                                                                        progress = (idx + p) / targetFiles.size.toFloat()
                                                                    }
                                                                )
                                                            }
                                                            res.onSuccess {
                                                                okCount++
                                                                lastPath = it.displayPath
                                                            }.onFailure { failCount++ }
                                                        }
                                                        running = false
                                                        batchLabel = ""
                                                        if (okCount > 0) {
                                                            haptics.success()
                                                            lastSavedPath = if (targetFiles.size == 1) lastPath
                                                            else "$okCount/${targetFiles.size} → Download/Velo/Converted"
                                                            onShowMessage(
                                                                if (failCount == 0) {
                                                                    if (isArabic) "اكتمل تحويل $okCount ملف!" else "Converted $okCount file(s)!"
                                                                } else {
                                                                    if (isArabic) "تم تحويل $okCount وفشل $failCount" else "Converted $okCount, failed $failCount"
                                                                }
                                                            )
                                                        } else {
                                                            haptics.warning()
                                                            onShowMessage(if (isArabic) "تعذرت المعالجة على الملفات المختارة" else "Couldn't convert the selected file(s)")
                                                        }
                                                    } else {
                                                        val res = runCatching {
                                                            when (tab) {
                                                                StudioToolTab.TRIM -> MediaConversionStudio.trimUri(
                                                                    ctx = context,
                                                                    inputUri = single.uri,
                                                                    baseName = single.name,
                                                                    startMs = (trimStartSec * 1000f).toLong(),
                                                                    endMs = (trimEndSec * 1000f).toLong(),
                                                                    onProgress = { progress = it }
                                                                )
                                                                StudioToolTab.GIF -> MediaConversionStudio.exportAnimatedGif(
                                                                    ctx = context,
                                                                    inputUri = single.uri,
                                                                    baseName = single.name,
                                                                    startMs = (gifStartSec * 1000f).toLong(),
                                                                    durationMs = (gifDurationSec * 1000f).toLong(),
                                                                    fps = gifFps,
                                                                    maxWidth = gifWidth,
                                                                    colors = gifColors,
                                                                    onProgress = { progress = it }
                                                                )
                                                                else -> error("handled by panel")
                                                            }
                                                        }
                                                        running = false
                                                        batchLabel = ""
                                                        res.onSuccess { saved ->
                                                            haptics.success()
                                                            lastSavedPath = saved.displayPath
                                                            onShowMessage(
                                                                if (isArabic) "اكتملت المعالجة وتم الحفظ!"
                                                                else "Done! Saved to Converted folder."
                                                            )
                                                        }.onFailure { err ->
                                                            haptics.warning()
                                                            onShowMessage(
                                                                if (isArabic) "تعذرت المعالجة: ${err.localizedMessage ?: "صيغة غير مدعومة"}"
                                                                else "Failed: ${err.localizedMessage ?: "Unsupported file"}"
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("studio_run_button")
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

/** Non-scrolling 2x3 grid of Mimo/Duolingo 3D tool switcher tabs. */
@Composable
private fun StudioToolTabsGrid(
    selectedTab: StudioToolTab,
    compressFocus: StudioCompressFocus,
    isArabic: Boolean,
    enabled: Boolean,
    onSelect: (StudioToolTab) -> Unit
) {
    val rows = remember {
        listOf(
            listOf(StudioToolTab.CONVERT, StudioToolTab.TRIM, StudioToolTab.SUBTITLES),
            listOf(StudioToolTab.AUDIO, StudioToolTab.GIF, StudioToolTab.COMPRESS)
        )
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEach { rowTabs ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowTabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val accent = studioTabColor(tab, if (tab == StudioToolTab.COMPRESS && isSelected) compressFocus else StudioCompressFocus.FILES)
                    StudioToolTabButton(
                        label = if (isArabic) tab.titleAr else tab.titleEn,
                        icon = if (tab == StudioToolTab.COMPRESS && isSelected && compressFocus == StudioCompressFocus.IMAGE) {
                            VeloIcons.ShrinkImage
                        } else tab.icon,
                        color = accent,
                        selected = isSelected,
                        enabled = enabled,
                        onClick = { onSelect(tab) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("studio_switcher_${tab.name.lowercase()}")
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioToolTabButton(
    label: String,
    icon: ImageVector,
    color: Color,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val reduce = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val lipHeight = if (selected) 3.5.dp else 3.dp
    val offsetY by animateDpAsState(
        targetValue = if (pressed && enabled && !reduce) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduce),
        label = "studio_tab_btn_y"
    )
    val shape = RoundedCornerShape(14.dp)
    val faceBrush = if (selected) {
        Brush.linearGradient(listOf(lerp(color, Color.White, 0.05f), lerp(color, Color.Black, 0.16f)))
    } else {
        val tintBg = lerp(colors.surface, color, if (colors.isDark) 0.22f else 0.14f)
        Brush.linearGradient(listOf(tintBg, tintBg))
    }
    val lipColor = if (selected) {
        veloLipColor(color, isDark = false)
    } else {
        veloLipColor(color, isDark = colors.isDark).copy(alpha = if (colors.isDark) 0.55f else 0.42f)
    }
    val borderColor = if (selected) {
        Color.White.copy(alpha = 0.28f)
    } else {
        color.copy(alpha = if (colors.isDark) 0.58f else 0.45f)
    }
    val fgColor = if (selected) Color.White else colors.textPrimary

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .veloPressScale(source, enabled = enabled, pressedScale = 0.95f)
            .clip(shape)
            .background(lipColor)
            .semantics { this.selected = selected }
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = null,
                role = Role.Tab
            ) {
                haptics.tick()
                onClick()
            }
            .padding(bottom = lipHeight),
        propagateMinConstraints = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = offsetY)
                .clip(shape)
                .background(faceBrush)
                .drawWithContent {
                    drawContent()
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (selected) 0.24f else if (colors.isDark) 0.08f else 0.40f),
                        topLeft = Offset(size.width * 0.08f, 2.dp.toPx()),
                        size = Size(size.width * 0.84f, 2.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )
                }
                .border(1.5.dp, borderColor, shape)
                .padding(horizontal = 6.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) fgColor else color,
                modifier = Modifier
                    .size(16.dp)
                    .veloIdleFloat(enabled = selected, amplitudeDp = 1.0f, periodMs = 2800)
            )
            Text(
                text = label,
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold, lineHeight = 1.35.em),
                color = fgColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
